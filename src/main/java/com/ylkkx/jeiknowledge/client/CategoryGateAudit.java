package com.ylkkx.jeiknowledge.client;

import com.ylkkx.jeiknowledge.JeiAdvancement;
import com.ylkkx.jeiknowledge.config.JeiConfig;
import com.ylkkx.jeiknowledge.gate.RecipeGate;
import com.ylkkx.jeiknowledge.mixin.RecipeRegistryAccessor;
import com.ylkkx.jeiknowledge.mode.KnowledgeFreeze;

import mezz.jei.api.IJeiRuntime;
import mezz.jei.api.recipe.IRecipeCategory;
import mezz.jei.api.recipe.IRecipeWrapper;
import mezz.jei.api.recipe.IIngredientType;
import mezz.jei.collect.ListMultiMap;
import mezz.jei.ingredients.Ingredients;
import mezz.jei.recipes.RecipeRegistry;

import net.minecraft.client.Minecraft;
import net.minecraft.item.ItemStack;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;

@SideOnly(Side.CLIENT)
public final class CategoryGateAudit {

    private static final int MAX_LEAK_RECIPES_PER_CATEGORY = 5;

    private static final int MAX_DETAIL_CHARS = 400;

    private static final AtomicBoolean RUNNING = new AtomicBoolean(false);

    private CategoryGateAudit() {
    }

    private static boolean enabled() {
        return JeiConfig.isAuditCategories()
                || Boolean.getBoolean("jeiknowledge.audit.categories");
    }

    public static void scheduleDump(final String trigger) {
        if (!enabled()) {
            return;
        }
        Thread thread = new Thread(() -> {
            try {
                Thread.sleep(2500L);
            } catch (InterruptedException ignored) {
                Thread.currentThread().interrupt();
                return;
            }
            Minecraft mc = Minecraft.getMinecraft();
            if (mc == null) {
                return;
            }
            mc.addScheduledTask(() -> dump(trigger));
        }, "jeiknowledge-category-audit");
        thread.setDaemon(true);
        thread.start();
    }

    public static void dump(final String trigger) {
        if (!enabled()) {
            return;
        }
        Minecraft mc = Minecraft.getMinecraft();
        if (mc != null && !mc.isCallingFromMinecraftThread()) {
            mc.addScheduledTask(() -> dumpNow(trigger));
            return;
        }
        dumpNow(trigger);
    }

    private static void dumpNow(String trigger) {
        if (!KnowledgeClient.isReady()) {
            return;
        }
        IJeiRuntime runtime = KnowledgeClient.currentRuntime();
        if (runtime == null) {
            return;
        }
        RecipeRegistry registry = registryOf(runtime);
        if (registry == null) {
            JeiAdvancement.LOGGER.info(
                    "[JEI Advancement][AUDIT] trigger={} skipped: RecipeRegistry unavailable", trigger);
            return;
        }
        if (!RUNNING.compareAndSet(false, true)) {
            return;
        }
        try {
            runAudit(trigger, registry, KnowledgeFreeze.isClientCreative());
        } catch (Throwable t) {
            JeiAdvancement.LOGGER.warn("[JEI Advancement][AUDIT] audit failed", t);
        } finally {
            RUNNING.set(false);
        }
    }

    @SuppressWarnings("unchecked")
    private static void runAudit(String trigger, RecipeRegistry registry, boolean creative) {
        RecipeRegistryAccessor accessor = (RecipeRegistryAccessor) (Object) registry;
        List<IRecipeCategory> categories = accessor.jeiknowledge$getAllRecipeCategories();
        if (categories == null) {
            return;
        }
        ListMultiMap<IRecipeCategory, IRecipeWrapper> rawByCategory =
                accessor.jeiknowledge$getRecipeWrappersForCategories();

        int version = RecipeGate.version();
        int unlocked = RecipeGate.getUnlockedUids().size();
        JeiAdvancement.LOGGER.info(
                "[JEI Advancement][AUDIT] ===== category gate audit: trigger={}, version={}, unlockedUids={}, categories={}, creative={} =====",
                trigger, version, unlocked, categories.size(), creative);
        if (creative) {
            JeiAdvancement.LOGGER.info(
                    "[JEI Advancement][AUDIT] creative mode: gate is bypassed, only category list is reported");
        }

        List<CategoryRow> rows = new ArrayList<>();
        List<String> leakCategories = new ArrayList<>();
        List<String> policyCategories = new ArrayList<>();
        int shown = 0;
        int ok = 0;
        int leak = 0;

        for (IRecipeCategory category : categories) {
            if (category == null) {
                continue;
            }
            String uid;
            String title;
            try {
                uid = category.getUid();
                title = category.getTitle();
            } catch (Throwable t) {
                continue;
            }
            if (uid == null || uid.isEmpty()) {
                continue;
            }

            boolean shownCategory = KnowledgeClient.isCategoryVisible(uid);
            boolean policyVisible =
                    JeiConfig.policyFor(uid) == JeiConfig.InfoCategoryPolicy.ALWAYS_VISIBLE;

            List<IRecipeWrapper> rawWrappers = rawWrappersOf(rawByCategory, category);
            List<IRecipeWrapper> visibleWrappers;
            try {
                visibleWrappers = registry.getRecipeWrappers(category);
            } catch (Throwable t) {
                visibleWrappers = Collections.emptyList();
            }
            int rawCount = rawWrappers == null ? -1 : rawWrappers.size();
            int visibleCount = visibleWrappers == null ? 0 : visibleWrappers.size();

            CategoryRow row = new CategoryRow(uid, title, rawCount, visibleCount);
            if (creative) {

                if (shownCategory) {
                    row.status = "SHOWN_CREATIVE";
                    shown++;
                }
            } else if (shownCategory) {
                shown++;
                if (policyVisible) {
                    row.status = "SHOWN_POLICY";
                    policyCategories.add(uid);
                } else if (visibleCount == 0) {
                    row.status = "EMPTY_BUT_SHOWN";
                    row.leaks.add(new Leak("EMPTY_BUT_SHOWN", "category has no visible recipe"));
                    leakCategories.add(uid);
                } else {
                    row.leaks.addAll(checkVisibleWrappers(visibleWrappers));
                    if (row.leaks.isEmpty()) {
                        row.status = "OK";
                        ok++;
                    } else {
                        row.status = "LEAK";
                        leakCategories.add(uid);
                    }
                }
            } else {
                row.status = "HIDDEN";
            }
            if ("LEAK".equals(row.status) || "EMPTY_BUT_SHOWN".equals(row.status)) {
                leak++;
            }
            rows.add(row);
        }

        for (CategoryRow row : rows) {
            logRow(row);
        }

        JeiAdvancement.LOGGER.info(
                "[JEI Advancement][AUDIT] ===== summary: shown={}, ok={}, leak={}, shownByPolicy={}, total={} =====",
                shown, ok, leak, policyCategories.size(), rows.size());
        for (CategoryRow row : rows) {
            if (row.leaks.isEmpty()) {
                continue;
            }
            Map<String, Integer> reasons = new LinkedHashMap<>();
            for (Leak l : row.leaks) {
                Integer old = reasons.get(l.reason);
                reasons.put(l.reason, old == null ? 1 : old + 1);
            }
            JeiAdvancement.LOGGER.info(
                    "[JEI Advancement][AUDIT] LEAK-CATEGORY {} leaks={} reasons={}",
                    row.uid, row.leaks.size(), reasons);
        }
        if (!policyCategories.isEmpty()) {
            JeiAdvancement.LOGGER.info(
                    "[JEI Advancement][AUDIT] SHOWN-BY-POLICY (infoCategories.whitelist) -> {}", policyCategories);
        }
        JeiAdvancement.LOGGER.info(
                "[JEI Advancement][AUDIT] ===== audit done: {} suspicious categor(ies) =====", leakCategories.size());
    }

    private static List<IRecipeWrapper> rawWrappersOf(
            ListMultiMap<IRecipeCategory, IRecipeWrapper> rawByCategory, IRecipeCategory category) {
        if (rawByCategory == null) {
            return null;
        }
        try {
            if (!rawByCategory.containsKey(category)) {
                return Collections.emptyList();
            }
            List<IRecipeWrapper> list = rawByCategory.get(category);
            return list == null ? Collections.<IRecipeWrapper>emptyList() : list;
        } catch (Throwable t) {
            return null;
        }
    }

    private static List<Leak> checkVisibleWrappers(List<IRecipeWrapper> visibleWrappers) {
        List<Leak> leaks = new ArrayList<>();
        if (visibleWrappers == null) {
            return leaks;
        }
        for (IRecipeWrapper wrapper : visibleWrappers) {
            Leak leak = checkWrapper(wrapper);
            if (leak != null) {
                leaks.add(leak);
            }
        }
        return leaks;
    }

    private static Leak checkWrapper(IRecipeWrapper wrapper) {
        if (wrapper == null) {
            return null;
        }
        StrictVerdict strict = strictVerdict(wrapper);
        if (strict.visible) {
            return null;
        }

        if ("ZERO_INGREDIENT".equals(strict.reason) && !JeiConfig.isHideZeroIngredientRecipes()) {
            return null;
        }
        boolean gateVisible = true;
        try {
            gateVisible = KnowledgeClient.isRecipeUnlocked(wrapper);
        } catch (Throwable ignored) {

        }
        if (!gateVisible) {
            return new Leak("HIDE_MISSED", describe(wrapper));
        }
        return new Leak(strict.reason, describe(wrapper) + " " + strict.detail);
    }

    private static StrictVerdict strictVerdict(IRecipeWrapper wrapper) {
        StrictVerdict verdict = new StrictVerdict();
        try {
            Ingredients ingredients = new Ingredients();
            wrapper.getIngredients(ingredients);
            scanSide(ingredients, true, verdict);
            scanSide(ingredients, false, verdict);
        } catch (Throwable t) {
            verdict.visible = false;
            verdict.reason = "EVALUATE_ERROR";
            verdict.detail = String.valueOf(t);
            return verdict;
        }

        if (verdict.sawItemInput) {
            verdict.visible = verdict.anyItemUnlocked;
            verdict.reason = verdict.visible ? "OK" : "ALL_ITEM_INPUT_LOCKED";
        } else if (verdict.sawNonItemInput) {
            verdict.visible = verdict.anyNonItemUnlocked || verdict.anyOutputUnlocked;
            verdict.reason = verdict.visible ? "OK"
                    : (verdict.unresolved > 0 ? "UNRESOLVED_INGREDIENT" : "NON_ITEM_INPUT_LOCKED");
        } else if (verdict.sawOutput) {
            verdict.visible = verdict.anyOutputUnlocked;
            verdict.reason = verdict.visible ? "OK" : "OUTPUT_LOCKED";
        } else {
            verdict.visible = false;
            verdict.reason = "ZERO_INGREDIENT";
        }
        return verdict;
    }

    @SuppressWarnings("rawtypes")
    private static void scanSide(Ingredients ingredients, boolean inputSide, StrictVerdict verdict) {
        Map map = inputSide ? ingredients.getInputIngredients() : ingredients.getOutputIngredients();
        if (map == null || map.isEmpty()) {
            return;
        }
        for (Object key : new ArrayList(map.keySet())) {
            IIngredientType type = (IIngredientType) key;
            List<List> slots;
            try {
                slots = inputSide ? ingredients.getInputs(type) : ingredients.getOutputs(type);
            } catch (Throwable ignored) {
                slots = null;
            }
            if (slots == null) {
                List flat = (List) map.get(key);
                if (flat == null || flat.isEmpty()) {
                    continue;
                }
                slots = Collections.singletonList(flat);
            }
            for (List slot : slots) {
                if (slot == null || slot.isEmpty()) {
                    continue;
                }
                for (Object alt : slot) {
                    if (alt == null) {
                        continue;
                    }
                    if (alt instanceof ItemStack && ((ItemStack) alt).isEmpty()) {
                        continue;
                    }
                    Set<String> uids = KnowledgeClient.uidsFor(alt);
                    boolean unresolved = uids.isEmpty();
                    boolean unlocked = !unresolved && KnowledgeClient.isIngredientVisible(alt);
                    if (inputSide) {
                        if (alt instanceof ItemStack) {
                            verdict.sawItemInput = true;
                            if (unlocked) {
                                verdict.anyItemUnlocked = true;
                            }
                        } else {
                            verdict.sawNonItemInput = true;
                            if (unlocked) {
                                verdict.anyNonItemUnlocked = true;
                            }
                        }
                    } else {
                        verdict.sawOutput = true;
                        if (unlocked) {
                            verdict.anyOutputUnlocked = true;
                        }
                    }
                    if (unresolved) {
                        verdict.unresolved++;
                    } else if (!unlocked) {
                        verdict.locked++;
                    }
                    verdict.appendCandidate(inputSide, alt, uids, unresolved, unlocked);
                }
            }
        }
    }

    private static RecipeRegistry registryOf(IJeiRuntime runtime) {
        Object registry = runtime.getRecipeRegistry();
        return registry instanceof RecipeRegistry ? (RecipeRegistry) registry : null;
    }

    private static String describe(IRecipeWrapper wrapper) {
        return "class=" + wrapper.getClass().getName();
    }

    private static void logRow(CategoryRow row) {
        JeiAdvancement.LOGGER.info(
                "[JEI Advancement][AUDIT] {} uid='{}' title='{}' raw={} visible={} leaks={}",
                row.status, row.uid, row.title, row.raw, row.visible, row.leaks.size());
        if (row.leaks.isEmpty()) {
            return;
        }
        int shown = 0;
        for (Leak leak : row.leaks) {
            JeiAdvancement.LOGGER.info(
                    "[JEI Advancement][AUDIT]   - {} {}", leak.reason, truncate(leak.detail));
            if (++shown >= MAX_LEAK_RECIPES_PER_CATEGORY) {
                JeiAdvancement.LOGGER.info(
                        "[JEI Advancement][AUDIT]   - ... {} more", row.leaks.size() - shown);
                break;
            }
        }
    }

    private static String truncate(String text) {
        if (text == null) {
            return "";
        }
        return text.length() <= MAX_DETAIL_CHARS ? text : text.substring(0, MAX_DETAIL_CHARS) + "...";
    }

    private static final class CategoryRow {
        final String uid;
        final String title;
        final int raw;
        final int visible;
        final List<Leak> leaks = new ArrayList<>();
        String status = "HIDDEN";

        CategoryRow(String uid, String title, int raw, int visible) {
            this.uid = uid;
            this.title = title;
            this.raw = raw;
            this.visible = visible;
        }
    }

    private static final class Leak {
        final String reason;
        final String detail;

        Leak(String reason, String detail) {
            this.reason = reason;
            this.detail = detail;
        }
    }

    private static final class StrictVerdict {
        boolean sawItemInput;
        boolean sawNonItemInput;
        boolean sawOutput;
        boolean anyItemUnlocked;
        boolean anyNonItemUnlocked;
        boolean anyOutputUnlocked;
        boolean visible;
        int unresolved;
        int locked;
        String reason = "OK";
        String detail = "";

        @SuppressWarnings("rawtypes")
        void appendCandidate(boolean inputSide, Object alt, Set<String> uids, boolean unresolved, boolean unlocked) {
            if (detail.length() >= MAX_DETAIL_CHARS) {
                return;
            }
            if (detail.isEmpty()) {
                detail = (inputSide ? "inputs=" : "outputs=");
            }
            detail = detail + (unresolved ? "?" : (unlocked ? "+" : "-"))
                    + (uids.isEmpty() ? alt.getClass().getSimpleName() : uids)
                    + " ";
        }
    }
}
