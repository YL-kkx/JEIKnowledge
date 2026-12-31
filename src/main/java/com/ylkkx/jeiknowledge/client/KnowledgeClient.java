package com.ylkkx.jeiknowledge.client;

import com.ylkkx.jeiknowledge.JeiAdvancement;
import com.ylkkx.jeiknowledge.config.JeiConfig;
import com.ylkkx.jeiknowledge.gate.RecipeGate;
import com.ylkkx.jeiknowledge.knowledge.KnowledgeEntry;
import com.ylkkx.jeiknowledge.knowledge.KnowledgeRegistry;
import com.ylkkx.jeiknowledge.knowledge.focus.ItemFocus;
import com.ylkkx.jeiknowledge.knowledge.focus.ItemFocusContributors;
import com.ylkkx.jeiknowledge.knowledge.focus.ItemFocusKind;
import com.ylkkx.jeiknowledge.mode.KnowledgeFreeze;
import com.ylkkx.jeiknowledge.network.PacketHandler;
import com.ylkkx.jeiknowledge.uid.UidResolver;
import com.ylkkx.jeiknowledge.visibility.VisibilityManager;

import mezz.jei.Internal;
import mezz.jei.api.IJeiRuntime;
import mezz.jei.api.IRecipeRegistry;
import mezz.jei.api.gui.IGuiIngredient;
import mezz.jei.api.gui.IGuiIngredientGroup;
import mezz.jei.api.ingredients.IIngredientHelper;
import mezz.jei.api.ingredients.IIngredientRegistry;
import mezz.jei.api.ingredients.IIngredients;
import mezz.jei.api.recipe.IFocus;
import mezz.jei.api.recipe.IIngredientType;
import mezz.jei.api.recipe.IRecipeCategory;
import mezz.jei.api.recipe.IRecipeWrapper;
import mezz.jei.gui.ingredients.IIngredientListElement;
import mezz.jei.ingredients.IngredientFilter;
import mezz.jei.ingredients.Ingredients;
import mezz.jei.recipes.RecipeRegistry;
import mezz.jei.runtime.JeiRuntime;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.PlayerControllerMP;
import net.minecraft.item.Item;
import net.minecraft.item.ItemBucket;
import net.minecraft.item.ItemStack;
import net.minecraft.world.GameType;
import net.minecraftforge.fluids.capability.IFluidHandlerItem;
import net.minecraftforge.oredict.OreDictionary;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;

@SideOnly(Side.CLIENT)
public final class KnowledgeClient {

    private static IIngredientRegistry ingredientRegistry;

    private static IJeiRuntime runtime;

    private static boolean ready;

    private static final Set<String> PENDING_UIDS = new LinkedHashSet<>();

    private static volatile int flushDelayTicks;

    private static final Set<String> CREATIVE_SEEN = new HashSet<>();

    private static volatile boolean visibilityDirty;

    private static volatile boolean ingredientRefreshDirty;

    private static long lastIngredientRefreshAt;

    private static int lastIngredientRefreshVersion = -1;

    private static final long INGREDIENT_REFRESH_THROTTLE_MS = 500L;

    private static final long RECIPE_REFRESH_INTERVAL_MS = 500L;

    private static volatile boolean recipeRefreshDirty;

    private static long lastRecipeRefreshAt;

    private static volatile boolean recipeDerivedDirty;

    private static long lastDerivedRefreshAt;

    private static final Set<String> TOUCHED_UIDS = new HashSet<>();

    private static volatile boolean elementFullReload;

    private static boolean LEGACY_STRICT_MODE =
            JeiConfig.isStrictSlots()
                    || "all".equalsIgnoreCase(System.getProperty("jeiknowledge.gate.mode", "any"));

    private static boolean DEBUG_GATE =
            JeiConfig.isDebugGate() || Boolean.getBoolean("jeiknowledge.debug.gate");

    private static final Set<String> DEBUG_LOGGED = new HashSet<>();

    private static final int DEBUG_LOGGED_LIMIT = 512;

    private static final Map<Object, CachedFlag> RECIPE_VISIBILITY =
            Collections.synchronizedMap(new IdentityHashMap<Object, CachedFlag>());

    private static final int RECIPE_VISIBILITY_LIMIT = 65536;

    private static final Map<String, CachedFlag> CATEGORY_VISIBILITY =
            Collections.synchronizedMap(new HashMap<String, CachedFlag>());

    private static final Object ELEMENT_CACHE_LOCK = new Object();
    private static List<IIngredientListElement> lastElementSource;
    private static List<IIngredientListElement> lastElementFiltered;
    private static int lastElementVersion = Integer.MIN_VALUE;
    private static int lastElementSize = -1;

    private static final Map<String, Boolean> WILDCARD_VISIBILITY =
            Collections.synchronizedMap(new HashMap<String, Boolean>());

    private static final int WILDCARD_VISIBILITY_LIMIT = 8192;

    private static volatile Set<String> wildcardCacheStamp;

    private static final class CachedFlag {
        private final int version;
        private final boolean value;

        private CachedFlag(int version, boolean value) {
            this.version = version;
            this.value = value;
        }
    }

    private static final Map<Object, Set<String>> UID_CACHE =
            Collections.synchronizedMap(new IdentityHashMap<Object, Set<String>>());

    private static final int UID_CACHE_LIMIT = 131072;

    private static final Map<IRecipeWrapper, Ingredients> INGREDIENTS_CACHE =
            Collections.synchronizedMap(new WeakHashMap<IRecipeWrapper, Ingredients>());

    private static final int INGREDIENTS_CACHE_LIMIT = 65536;

    private static final Set<String> LEARNED_SIGNATURES = new HashSet<>();

    private static final int LEARNED_SIGNATURE_LIMIT = 32768;

    private KnowledgeClient() {
    }

    public static void setIngredientRegistry(IIngredientRegistry registry) {
        ingredientRegistry = registry;
    }

    public static void setRuntime(IJeiRuntime jeiRuntime) {
        runtime = jeiRuntime;
        ready = ingredientRegistry != null;

        RecipeGate.bumpVersion();
        JeiAdvancement.LOGGER.info("[JEI Advancement] JEI runtime available. Gating active = {}", ready);
        JeiAdvancement.LOGGER.info("[JEI Advancement] Recipe gate mode = {}",
                LEGACY_STRICT_MODE ? "all-inputs (legacy strict)" : "any-input (JEI aligned)");
        if (ready) {

            ElementVisibilityCache.invalidateAll();

            JeiEntryIndex.rebuild(ingredientRegistry);
            refreshAfterKnowledgeChange();

            RecipeHideSync.rebuildAndSync(jeiRuntime);
            flushIngredientRefreshNow();
            logStartupDiagnostics(jeiRuntime);
        }
        if (Boolean.getBoolean("jeiknowledge.selftest")) {
            startSelfTest(jeiRuntime);
        }
    }

    public static boolean isReady() {
        return ready && ingredientRegistry != null;
    }

    static IJeiRuntime currentRuntime() {
        return runtime;
    }

    public static boolean hasIngredientRegistry() {
        return ingredientRegistry != null;
    }

    public static boolean isCreativeBypass() {
        return KnowledgeFreeze.isClientCreative();
    }

    @SideOnly(Side.CLIENT)
    public static boolean isCreativeModeNow() {
        Minecraft mc = Minecraft.getMinecraft();
        if (mc == null) {
            return false;
        }
        PlayerControllerMP controller = mc.playerController;
        if (controller != null) {
            GameType type = controller.getCurrentGameType();
            if (type != null) {
                return type.isCreative() || type == GameType.SPECTATOR;
            }
        }
        return mc.player != null && (mc.player.isCreative() || mc.player.isSpectator());
    }

    @SideOnly(Side.CLIENT)
    public static boolean updateCreativeBypass() {
        boolean creative = isCreativeModeNow();
        if (creative == KnowledgeFreeze.isClientCreative()) {
            return creative;
        }
        if (creative) {
            enterCreativeBypass();
        } else {
            leaveCreativeBypass();
        }
        return creative;
    }

    private static void deferPendingFlush(int ticks) {
        if (ticks > flushDelayTicks) {
            flushDelayTicks = ticks;
        }
    }

    private static void enterCreativeBypass() {

        KnowledgeFreeze.setClientCreative(true);
        RecipeGate.setBypassAll(true);

        TOUCHED_UIDS.clear();
        elementFullReload = true;
        refreshAfterKnowledgeChange();
        RecipeHideSync.onBypassChanged(true);
        flushIngredientRefreshNow();
        JeiAdvancement.LOGGER.info(
                "[JEI Advancement] Creative mode: knowledge frozen, all JEI entries visible "
                        + "({} known uid(s) kept).", RecipeGate.unlockedSnapshotView().size());
    }

    private static void leaveCreativeBypass() {
        KnowledgeFreeze.setClientCreative(false);
        RecipeGate.setBypassAll(false);

        TOUCHED_UIDS.clear();
        elementFullReload = true;

        Set<String> deferred = ClientPacketBridge.takeDeferredSync();
        if (deferred != null) {
            ClientPacketBridge.applySync(deferred);
        } else {
            refreshAfterKnowledgeChange();
        }

        com.ylkkx.jeiknowledge.trigger.TriggerHandler.requestSilentRebaseline();

        deferPendingFlush(2);
        RecipeHideSync.onBypassChanged(false);
        flushIngredientRefreshNow();
        JeiAdvancement.LOGGER.info(
                "[JEI Advancement] Left creative mode: knowledge unfrozen ({} known uid(s)).",
                RecipeGate.unlockedSnapshotView().size());
    }

    public static void applyGateConfig() {
        DEBUG_GATE = JeiConfig.isDebugGate() || Boolean.getBoolean("jeiknowledge.debug.gate");
        LEGACY_STRICT_MODE = JeiConfig.isStrictSlots()
                || "all".equalsIgnoreCase(System.getProperty("jeiknowledge.gate.mode", "any"));
        DEBUG_LOGGED.clear();

        TOUCHED_UIDS.clear();
        elementFullReload = true;
        invalidateVisibilityCaches();
        refreshAfterKnowledgeChange();
        RecipeHideSync.onConfigChanged();
        flushIngredientRefreshNow();
        CategoryGateAudit.dump("config-reload");
    }

    public static void refreshAfterKnowledgeChange() {
        if (!isReady()) {
            return;
        }
        Minecraft mc = Minecraft.getMinecraft();
        if (mc == null) {
            return;
        }
        Runnable task = () -> {
            try {

                recipeDerivedDirty = true;
                invalidateVisibilityCaches();
                RecipeGate.bumpVersion();

                recipeRefreshDirty = true;
                ingredientRefreshDirty = true;
            } catch (Throwable t) {
                JeiAdvancement.LOGGER.warn("[JEI Advancement] Failed to refresh JEI visibility", t);
            }
        };
        if (mc.isCallingFromMinecraftThread()) {
            task.run();
        } else {
            mc.addScheduledTask(task);
        }
    }

    private static void invalidateVisibilityCaches() {
        RECIPE_VISIBILITY.clear();
        CATEGORY_VISIBILITY.clear();
        synchronized (WILDCARD_VISIBILITY) {
            WILDCARD_VISIBILITY.clear();
            wildcardCacheStamp = null;
        }
        synchronized (ELEMENT_CACHE_LOCK) {
            lastElementSource = null;
            lastElementFiltered = null;
            lastElementVersion = Integer.MIN_VALUE;
            lastElementSize = -1;
        }
    }

    @SideOnly(Side.CLIENT)
    public static void tickIngredientRefresh() {
        Minecraft mc = Minecraft.getMinecraft();
        if (mc == null) {
            return;
        }
        long now = System.currentTimeMillis();

        if (recipeDerivedDirty && now - lastDerivedRefreshAt >= RECIPE_REFRESH_INTERVAL_MS) {
            recipeDerivedDirty = false;
            lastDerivedRefreshAt = now;
            RecipeHideSync.refreshDerivedOutputs();

            Collection<String> derivedDelta = RecipeHideSync.drainDerivedDeltaUids();
            if (!derivedDelta.isEmpty()) {
                TOUCHED_UIDS.addAll(derivedDelta);
                invalidateVisibilityCaches();
                RecipeGate.bumpVersion();
            }
        }

        int version = RecipeGate.version();
        if (version != lastIngredientRefreshVersion
                && now - lastIngredientRefreshAt >= INGREDIENT_REFRESH_THROTTLE_MS) {
            if (doIngredientRefresh()) {
                lastIngredientRefreshVersion = version;
                lastIngredientRefreshAt = now;
                ingredientRefreshDirty = false;
            }
        }

        if (recipeRefreshDirty && now - lastRecipeRefreshAt >= RECIPE_REFRESH_INTERVAL_MS) {
            recipeRefreshDirty = false;
            lastRecipeRefreshAt = now;
            RecipeHideSync.onKnowledgeChanged();
        }
    }

    @SideOnly(Side.CLIENT)
    public static void flushIngredientRefreshNow() {

        recipeDerivedDirty = false;
        lastDerivedRefreshAt = System.currentTimeMillis();
        RecipeHideSync.refreshDerivedOutputs();
        Collection<String> derivedDelta = RecipeHideSync.drainDerivedDeltaUids();
        if (!derivedDelta.isEmpty()) {
            TOUCHED_UIDS.addAll(derivedDelta);
            RecipeGate.bumpVersion();
        }

        invalidateVisibilityCaches();
        if (doIngredientRefresh()) {
            ingredientRefreshDirty = false;
            lastIngredientRefreshAt = System.currentTimeMillis();
            lastIngredientRefreshVersion = RecipeGate.version();
        }

        recipeRefreshDirty = false;
        lastRecipeRefreshAt = System.currentTimeMillis();
        RecipeHideSync.onKnowledgeChanged();
    }

    private static boolean doIngredientRefresh() {
        Minecraft mc = Minecraft.getMinecraft();
        if (mc == null) {
            return false;
        }
        if (!mc.isCallingFromMinecraftThread()) {
            mc.addScheduledTask(KnowledgeClient::doIngredientRefresh);
            return false;
        }
        try {
            IngredientFilter filter = Internal.getIngredientFilter();
            if (filter == null) {
                return false;
            }

            filter.invalidateCache();

            ElementVisibilityCache.setTouchedUids(
                    elementFullReload || TOUCHED_UIDS.isEmpty()
                            ? null
                            : new HashSet<>(TOUCHED_UIDS));
            long startedAt = System.nanoTime();
            filter.updateHidden();
            long elapsedMs = (System.nanoTime() - startedAt) / 1_000_000L;
            if (elapsedMs >= 30L) {
                JeiAdvancement.LOGGER.warn(
                        "[JEI Advancement] IngredientFilter.updateHidden took {} ms", elapsedMs);
            }
            filter.invalidateCache();

            TOUCHED_UIDS.clear();
            elementFullReload = false;

            if (isJeiScreenOpen()) {
                long notifyStart = System.nanoTime();
                filter.notifyListenersOfChange();
                long notifyMs = (System.nanoTime() - notifyStart) / 1_000_000L;
                if (notifyMs >= 20L) {
                    JeiAdvancement.LOGGER.warn(
                            "[JEI Advancement] notifyListenersOfChange (incl. list rebuild) took {} ms", notifyMs);
                }
            }
            return true;
        } catch (Throwable t) {
            JeiAdvancement.LOGGER.warn("[JEI Advancement] Failed to refresh ingredient visibility", t);
            return false;
        }
    }

    private static boolean isJeiScreenOpen() {
        Minecraft mc = Minecraft.getMinecraft();
        if (mc == null) {
            return false;
        }

        return mc.currentScreen != null;
    }

    public static void resetClientKnowledge() {
        PENDING_UIDS.clear();
        visibilityDirty = false;
        ingredientRefreshDirty = false;
        lastIngredientRefreshAt = 0L;
        lastIngredientRefreshVersion = -1;
        recipeRefreshDirty = false;
        lastRecipeRefreshAt = 0L;
        flushDelayTicks = 0;

        TOUCHED_UIDS.clear();
        elementFullReload = true;

        CREATIVE_SEEN.clear();

        KnowledgeFreeze.setClientCreative(false);
        RecipeGate.setBypassAll(false);
        RecipeHideSync.reset();
        RecipeGate.reset();

        com.ylkkx.jeiknowledge.network.KnowledgeSyncClient.reset();

        KnowledgeRegistry.clear();

        LEARNED_SIGNATURES.clear();

        com.ylkkx.jeiknowledge.trigger.TriggerHandler.requestFullRescan();
        invalidateVisibilityCaches();
        ElementVisibilityCache.invalidateAll();
        refreshAfterKnowledgeChange();
        JeiAdvancement.LOGGER.info("[JEI Advancement] Client knowledge reset (world unloaded).");
    }

    public static boolean isRecipesGuiOpen() {
        Minecraft mc = Minecraft.getMinecraft();
        if (mc == null || mc.currentScreen == null) {
            return false;
        }
        return mc.currentScreen instanceof mezz.jei.gui.recipes.RecipesGui;
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    public static Set<String> uidsFor(Object ingredient) {
        if (ingredient == null || ingredientRegistry == null) {
            return Collections.emptySet();
        }
        boolean cacheable = ingredient instanceof ItemStack;
        if (cacheable) {
            Set<String> cached = UID_CACHE.get(ingredient);
            if (cached != null) {
                return cached;
            }
        }
        Set<String> uids = new HashSet<>();
        try {
            IIngredientHelper helper = ingredientRegistry.getIngredientHelper(ingredient);
            if (helper != null) {
                String unique = helper.getUniqueId(ingredient);
                String wildcard = helper.getWildcardId(ingredient);
                boolean hasUnique = unique != null && !unique.isEmpty();
                if (hasUnique) {
                    uids.add(unique);
                }
                if (wildcard != null && !wildcard.isEmpty() && (!hasUnique || wildcard.equals(unique))) {
                    uids.add(wildcard);
                }
            }
        } catch (Throwable t) {
            JeiAdvancement.LOGGER.debug("[JEI Advancement] Failed to resolve uid for {}", ingredient, t);
        }
        if (cacheable && !uids.isEmpty()) {
            if (UID_CACHE.size() >= UID_CACHE_LIMIT) {
                UID_CACHE.clear();
            }
            UID_CACHE.put(ingredient, uids);
        }
        return uids;
    }

    public static String identityUid(ItemStack stack) {
        if (stack == null || stack.isEmpty()) {
            return null;
        }
        if (stack.getMetadata() == UidResolver.WILDCARD_META) {

            return UidResolver.itemWildcardUid(stack);
        }
        if (ingredientRegistry != null) {
            try {
                IIngredientHelper helper = ingredientRegistry.getIngredientHelper(stack);
                if (helper != null) {
                    String unique = helper.getUniqueId(stack);
                    if (unique != null && !unique.isEmpty()) {
                        return unique;
                    }
                }
            } catch (Throwable t) {
                JeiAdvancement.LOGGER.debug("[JEI Advancement] identityUid failed for {}", stack, t);
            }
        }

        return UidResolver.itemUid(stack);
    }

    private static final Set<String> UID_FAIL_LOGGED = new HashSet<>();

    private static void logUidResolveFailure(ItemStack stack) {
        try {
            if (UID_FAIL_LOGGED.size() >= 64) {
                return;
            }
            String name = stack.getItem() == null || stack.getItem().getRegistryName() == null
                    ? "unknown" : stack.getItem().getRegistryName().toString();
            String key = name + "#" + stack.getMetadata();
            if (UID_FAIL_LOGGED.add(key)) {
                JeiAdvancement.LOGGER.info(
                        "[JEI Advancement] uid resolve failed (fail-closed -> hidden): {}", stack);
            }
        } catch (Throwable ignored) {

        }
    }

    public static boolean isIngredientVisible(Object ingredient) {
        if (KnowledgeFreeze.isClientCreative()) {

            return true;
        }
        if (ingredient == null || ingredientRegistry == null) {
            return true;
        }
        boolean isStack = ingredient instanceof ItemStack;
        if (isStack && ((ItemStack) ingredient).isEmpty()) {

            return false;
        }
        Set<String> uids = uidsFor(ingredient);
        if (uids.isEmpty()) {
            if (isStack) {

                logUidResolveFailure((ItemStack) ingredient);
                return false;
            }

            return true;
        }
        if (RecipeGate.isUnlockedAny(uids)) {
            return true;
        }

        if (ingredient instanceof ItemStack
                && ((ItemStack) ingredient).getMetadata() == OreDictionary.WILDCARD_VALUE) {
            return isAnyVariantUnlocked(UidResolver.itemWildcardUid((ItemStack) ingredient));
        }
        return false;
    }

    public static boolean isVisibleByCachedUids(Set<String> uids, String wildcardBase, boolean itemStack) {
        if (KnowledgeFreeze.isClientCreative()) {
            return true;
        }
        if (uids == null || uids.isEmpty()) {
            return !itemStack;
        }
        if (RecipeGate.isUnlockedAny(uids)) {
            return true;
        }
        return wildcardBase != null && isAnyVariantUnlocked(wildcardBase);
    }

    private static boolean isListedIngredientVisible(Object ingredient) {
        return isIngredientVisible(ingredient)
                || RecipeHideSync.isDerivedOutputVisible(uidsFor(ingredient));
    }

    static boolean isVisibleForListByCachedUids(Set<String> uids, String wildcardBase, boolean itemStack) {
        return isVisibleByCachedUids(uids, wildcardBase, itemStack)
                || RecipeHideSync.isDerivedOutputVisible(uids);
    }

    public static boolean isIngredientLocked(Object ingredient) {
        if (KnowledgeFreeze.isClientCreative() || ingredientRegistry == null) {
            return false;
        }
        if (!(ingredient instanceof ItemStack)) {
            return false;
        }
        ItemStack stack = (ItemStack) ingredient;
        if (stack.isEmpty()) {
            return false;
        }
        Set<String> uids = uidsFor(stack);
        if (uids.isEmpty()) {

            return false;
        }
        if (RecipeGate.isUnlockedAny(uids)) {
            return false;
        }
        if (stack.getMetadata() == OreDictionary.WILDCARD_VALUE
                && isAnyVariantUnlocked(UidResolver.itemWildcardUid(stack))) {
            return false;
        }
        return true;
    }

    private static boolean isAnyVariantUnlocked(String baseUid) {
        if (baseUid == null || baseUid.isEmpty()) {
            return false;
        }
        if (RecipeGate.isBypassAll()) {
            return true;
        }
        Set<String> knowledge = RecipeGate.unlockedSnapshotView();
        Boolean cached;
        synchronized (WILDCARD_VISIBILITY) {
            if (knowledge != wildcardCacheStamp) {
                WILDCARD_VISIBILITY.clear();
                wildcardCacheStamp = knowledge;
            }
            cached = WILDCARD_VISIBILITY.get(baseUid);
        }
        if (cached != null) {
            return cached.booleanValue();
        }
        boolean unlocked = RecipeGate.isUnlockedVariant(baseUid);
        if (!unlocked) {

            synchronized (WILDCARD_VISIBILITY) {
                if (WILDCARD_VISIBILITY.size() >= WILDCARD_VISIBILITY_LIMIT) {
                    WILDCARD_VISIBILITY.clear();
                }
                WILDCARD_VISIBILITY.put(baseUid, Boolean.FALSE);
            }
        }
        return unlocked;
    }

    public static void learnStack(ItemStack stack) {
        if (KnowledgeFreeze.isClientCreative()) {

            return;
        }
        learnStackInternal(stack, false);
    }

    public static void primeStack(ItemStack stack) {
        if (KnowledgeFreeze.isClientCreative() || stack == null || stack.isEmpty()
                || stack.getItem() == null) {
            return;
        }
        learnStackInternal(stack, true);
    }

    private static void learnStackInternal(ItemStack stack, boolean silent) {
        if (stack == null || stack.isEmpty() || stack.getItem() == null) {
            return;
        }
        if (!hasIngredientRegistry()) {
            return;
        }

        String identity = identityUid(stack);
        if (identity == null) {
            identity = UidResolver.itemUid(stack);
        }

        boolean registerOnly = silent || (identity != null && CREATIVE_SEEN.contains(identity));
        if (!registerOnly && identity != null && LEARNED_SIGNATURES.contains(identity)) {

            return;
        }

        Set<String> uids = new LinkedHashSet<>();
        uids.addAll(uidsFor(stack));

        uids.addAll(resolveContributorUids(stack));
        if (identity != null) {
            uids.add(identity);
        } else {
            uids.addAll(UidResolver.focusUids(stack));
        }
        if (uids.isEmpty()) {
            return;
        }

        rememberSignature(identity);

        KnowledgeEntry entry = KnowledgeRegistry.registerStack(stack, uids, identity);

        JeiEntryIndex.verify(entry);

        if (registerOnly) {

            if (silent && identity != null) {
                CREATIVE_SEEN.add(identity);
            }
            return;
        }

        Set<String> added = RecipeGate.unlock(uids);
        if (!added.isEmpty()) {

            RecipeHideSync.noteAddedUids(added);

            TOUCHED_UIDS.addAll(added);
            PENDING_UIDS.addAll(added);

            visibilityDirty = true;
        }
    }

    private static void rememberSignature(String signature) {
        if (signature == null) {
            return;
        }
        if (LEARNED_SIGNATURES.size() >= LEARNED_SIGNATURE_LIMIT) {

            LEARNED_SIGNATURES.clear();
        }
        LEARNED_SIGNATURES.add(signature);
    }

    public static void refreshIfDirty() {
        if (!visibilityDirty) {
            return;
        }
        visibilityDirty = false;
        refreshAfterKnowledgeChange();
    }

    private static Set<String> resolveContributorUids(ItemStack stack) {
        Set<String> uids = new LinkedHashSet<>();
        for (ItemFocus focus : ItemFocusContributors.contribute(stack)) {

            try {
                String fallback = focus.getUid();
                Set<String> resolution = Collections.emptySet();
                if (focus.hasJeiIngredient()) {
                    resolution = uidsFor(focus.getJeiIngredient());
                }
                if (!resolution.isEmpty()) {
                    uids.addAll(resolution);
                } else if (fallback != null && !fallback.isEmpty()) {
                    uids.add(fallback);
                }
            } catch (Throwable t) {
                JeiAdvancement.LOGGER.debug("[JEI Advancement] Focus resolve failed for {}", stack, t);
            }
        }
        return uids;
    }

    public static void onKnowledgeSynced() {
        visibilityDirty = false;

        LEARNED_SIGNATURES.clear();

        com.ylkkx.jeiknowledge.trigger.TriggerHandler.requestFullRescan();
        JeiAdvancement.LOGGER.info("[JEI Advancement] Client knowledge synced: {} uid(s).",
                RecipeGate.unlockedSnapshotView().size());

        TOUCHED_UIDS.clear();
        elementFullReload = true;
        RecipeHideSync.markFullResync();
        refreshAfterKnowledgeChange();
        flushIngredientRefreshNow();

        CategoryGateAudit.scheduleDump("knowledge-sync");
    }

    public static void flushPending() {
        if (PENDING_UIDS.isEmpty()) {
            return;
        }
        if (KnowledgeFreeze.isClientCreative()) {

            return;
        }
        if (flushDelayTicks > 0) {
            flushDelayTicks--;
            return;
        }
        Minecraft mc = Minecraft.getMinecraft();
        if (mc == null || mc.getConnection() == null) {
            return;
        }
        Set<String> batch = new HashSet<>(PENDING_UIDS);
        PENDING_UIDS.clear();
        PacketHandler.requestUnlock(batch);
        JeiAdvancement.LOGGER.info("[JEI Advancement] Reported {} new uid(s) to server.", batch.size());
    }

    public static List<IIngredientListElement> filterIngredients(List<IIngredientListElement> elements) {
        if (elements == null || elements.isEmpty()) {
            return elements;
        }
        if (KnowledgeFreeze.isClientCreative()) {

            return elements;
        }
        if (ingredientRegistry == null) {
            return elements;
        }
        int version = RecipeGate.version();
        synchronized (ELEMENT_CACHE_LOCK) {
            if (lastElementFiltered != null
                    && version == lastElementVersion
                    && elements == lastElementSource
                    && elements.size() == lastElementSize) {
                return lastElementFiltered;
            }
        }

        List<IIngredientListElement> filtered = new ArrayList<>(elements.size());
        for (IIngredientListElement element : elements) {
            Object ingredient = element == null ? null : element.getIngredient();

            if (element != null && element.isVisible() && isListedIngredientVisible(ingredient)) {
                filtered.add(element);
            }
        }

        if (RecipeGate.version() == version) {
            synchronized (ELEMENT_CACHE_LOCK) {
                lastElementVersion = version;
                lastElementSource = elements;
                lastElementSize = elements.size();
                lastElementFiltered = filtered.size() == elements.size() ? elements : filtered;
            }
        }
        return filtered.size() == elements.size() ? elements : filtered;
    }

    public static List filterRecipes(List wrappers) {
        if (wrappers == null || wrappers.isEmpty()) {
            return wrappers;
        }
        if (KnowledgeFreeze.isClientCreative()) {

            return wrappers;
        }
        if (ingredientRegistry == null) {
            return wrappers;
        }

        List<Object> filtered = new ArrayList<>(wrappers.size());
        for (Object wrapper : wrappers) {
            if (wrapper instanceof IRecipeWrapper) {
                boolean visible;
                try {
                    visible = isRecipeVisible((IRecipeWrapper) wrapper);
                } catch (Throwable t) {

                    visible = false;
                }
                if (visible) {
                    filtered.add(wrapper);
                }
            } else {
                filtered.add(wrapper);
            }
        }
        return filtered.size() == wrappers.size() ? wrappers : filtered;
    }

    public static List filterUnindexedRecipes(List wrappers) {
        if (wrappers == null || wrappers.isEmpty()) {
            return wrappers;
        }
        if (KnowledgeFreeze.isClientCreative() || ingredientRegistry == null) {
            return wrappers;
        }
        List<Object> filtered = new ArrayList<>(wrappers.size());
        boolean changed = false;
        for (Object wrapper : wrappers) {
            if (!(wrapper instanceof IRecipeWrapper)) {
                filtered.add(wrapper);
                continue;
            }
            IRecipeWrapper recipe = (IRecipeWrapper) wrapper;
            if (RecipeHideSync.isIndexedWrapper(recipe)) {
                filtered.add(wrapper);
                continue;
            }
            boolean visible;
            try {
                visible = isRecipeVisible(recipe);
            } catch (Throwable t) {
                visible = false;
            }
            if (visible) {
                filtered.add(wrapper);
            } else {
                changed = true;
            }
        }
        return changed ? filtered : wrappers;
    }

    public static boolean isFocusIngredientLocked(IFocus<?> focus) {
        if (focus == null || !isReady()) {
            return false;
        }
        Object value = focus.getValue();
        if (value == null) {
            return false;
        }
        try {
            if (isIngredientVisible(value)) {
                return false;
            }

            if (focus.getMode() == IFocus.Mode.OUTPUT
                    && isDerivedOutputFocusValue(value)) {
                if (DEBUG_GATE) {
                    if (DEBUG_LOGGED.size() >= DEBUG_LOGGED_LIMIT) {
                        DEBUG_LOGGED.clear();
                    }
                    String key = "derived@" + RecipeGate.version() + "@" + uidsFor(value);
                    if (DEBUG_LOGGED.add(key)) {
                        JeiAdvancement.LOGGER.info(
                                "[JEI Advancement][GATE] R focus allowed for derived output: {}", uidsFor(value));
                    }
                }
                return false;
            }
            if (DEBUG_GATE) {

                if (DEBUG_LOGGED.size() >= DEBUG_LOGGED_LIMIT) {
                    DEBUG_LOGGED.clear();
                }
                String key = "focus@" + RecipeGate.version() + "@" + uidsFor(value);
                if (DEBUG_LOGGED.add(key)) {
                    JeiAdvancement.LOGGER.info(
                            "[JEI Advancement][GATE] R/U focus blocked: {} is not unlocked", uidsFor(value));
                }
            }
            return true;
        } catch (Throwable t) {

            return false;
        }
    }

    private static boolean isDerivedOutputFocusValue(Object value) {
        Set<String> uids = uidsFor(value);
        if (!uids.isEmpty() && RecipeHideSync.isDerivedOutputVisible(uids)) {
            return true;
        }
        return value instanceof ItemStack
                && ((ItemStack) value).getMetadata() == OreDictionary.WILDCARD_VALUE
                && RecipeHideSync.isDerivedOutputVariantVisible(
                        UidResolver.itemWildcardUid((ItemStack) value));
    }

    public static void pruneLockedCandidates(IGuiIngredientGroup<ItemStack> group) {
        if (group == null || !isReady() || KnowledgeFreeze.isClientCreative()) {
            return;
        }
        try {
            Map<Integer, ? extends IGuiIngredient<ItemStack>> slots = group.getGuiIngredients();
            if (slots == null || slots.isEmpty()) {
                return;
            }
            for (Map.Entry<Integer, ? extends IGuiIngredient<ItemStack>> entry : slots.entrySet()) {
                IGuiIngredient<ItemStack> slot = entry.getValue();
                List<ItemStack> all = slot == null ? null : slot.getAllIngredients();
                if (all == null || all.size() < 2) {
                    continue;
                }
                List<ItemStack> unlocked = new ArrayList<>(all.size());
                for (ItemStack stack : all) {
                    if (isIngredientVisible(stack)) {
                        unlocked.add(stack);
                    }
                }
                if (unlocked.isEmpty() || unlocked.size() == all.size()) {
                    continue;
                }

                group.set(entry.getKey(), unlocked);
            }
        } catch (Throwable t) {
            JeiAdvancement.LOGGER.debug("[JEI Advancement] Failed to prune locked recipe candidates", t);
        }
    }

    public static List filterRecipesForCategory(String categoryUid, List wrappers) {
        if (categoryUid == null || wrappers == null) {
            return filterRecipes(wrappers);
        }
        int version = RecipeGate.version();
        List filtered = filterRecipes(wrappers);

        if (RecipeGate.version() == version) {
            CATEGORY_VISIBILITY.put(categoryUid,
                    new CachedFlag(version, filtered != null && !filtered.isEmpty()));
        }
        if (DEBUG_GATE) {

            if (DEBUG_LOGGED.size() >= DEBUG_LOGGED_LIMIT) {
                DEBUG_LOGGED.clear();
            }
            if (filtered != null && !wrappers.isEmpty() && filtered.size() < wrappers.size()
                    && DEBUG_LOGGED.add("hidden@" + version + "@" + categoryUid)) {
                logHiddenRecipes(categoryUid, wrappers);
            }
            if (DEBUG_LOGGED.add(version + "@" + categoryUid)) {
                JeiAdvancement.LOGGER.info("[JEI Advancement][GATE] category {} raw={} -> visible={}",
                        categoryUid, wrappers == null ? 0 : wrappers.size(),
                        filtered == null ? 0 : filtered.size());
            }
        }
        return filtered;
    }

    private static void logHiddenRecipes(String categoryUid, List wrappers) {
        int shown = 0;
        for (Object o : wrappers) {
            if (!(o instanceof IRecipeWrapper)) {
                continue;
            }
            IRecipeWrapper wrapper = (IRecipeWrapper) o;
            if (isRecipeUnlocked(wrapper)) {
                continue;
            }
            JeiAdvancement.LOGGER.info("[JEI Advancement][GATE] hidden recipe in {}: {}",
                    categoryUid, describeGate(wrapper));
            if (++shown >= 5) {
                break;
            }
        }
    }

    @SuppressWarnings("rawtypes")
    public static String describeGate(IRecipeWrapper wrapper) {
        StringBuilder sb = new StringBuilder();
        sb.append(wrapper == null ? "null" : wrapper.getClass().getSimpleName());
        try {
            Ingredients ingredients = new Ingredients();
            wrapper.getIngredients(ingredients);
            int slotIndex = 0;
            for (IIngredientType type : typesOf(ingredients, true)) {
                for (List slot : slotLists(ingredients, type, true)) {
                    if (slot == null || slot.isEmpty()) {
                        continue;
                    }
                    sb.append(" inputs={");
                    int altIndex = 0;
                    for (Object alt : slot) {
                        if (altIndex++ >= 6) {
                            sb.append("...");
                            break;
                        }
                        sb.append(uidsFor(alt)).append(isCandidateVisible(alt) ? "+" : "-").append(' ');
                    }
                    sb.append("}");
                    if (++slotIndex >= 6) {
                        break;
                    }
                }
            }
            sb.append(" => ").append(isRecipeVisible(wrapper) ? "visible" : "hidden");
        } catch (Throwable t) {
            sb.append(" ERROR ").append(t);
        }
        return sb.toString();
    }

    public static boolean isRecipeUnlocked(IRecipeWrapper wrapper) {
        if (KnowledgeFreeze.isClientCreative()) {

            return true;
        }
        if (!isReady()) {
            return true;
        }
        return isRecipeVisible(wrapper);
    }

    private static boolean isRecipeVisible(IRecipeWrapper wrapper) {
        if (!JeiConfig.isGateEnabled()) {

            return true;
        }
        if (ingredientRegistry == null) {

            return true;
        }
        int version = RecipeGate.version();
        CachedFlag cached = RECIPE_VISIBILITY.get(wrapper);
        if (cached != null && cached.version == version) {
            return cached.value;
        }
        boolean visible = computeRecipeVisibility(wrapper);

        if (RecipeGate.version() == version) {
            if (RECIPE_VISIBILITY.size() >= RECIPE_VISIBILITY_LIMIT) {
                RECIPE_VISIBILITY.clear();
            }
            RECIPE_VISIBILITY.put(wrapper, new CachedFlag(version, visible));
        }
        return visible;
    }

    static boolean isRecipeVisibleForSync(IRecipeWrapper wrapper) {
        return isRecipeVisible(wrapper);
    }

    private static boolean computeRecipeVisibility(IRecipeWrapper wrapper) {
        try {
            Ingredients ingredients = ingredientsFor(wrapper);
            if (LEGACY_STRICT_MODE) {

                return computeRecipeVisibilityAllSlotsRequired(ingredients);
            }
            return computeRecipeVisibilityJeiAligned(ingredients);
        } catch (Throwable t) {
            if (DEBUG_GATE) {
                JeiAdvancement.LOGGER.warn("[JEI Advancement][GATE] evaluate failed for {}",
                        wrapper == null ? "null" : wrapper.getClass().getName(), t);
            } else {
                JeiAdvancement.LOGGER.debug("[JEI Advancement] Failed to evaluate recipe visibility", t);
            }
            return false;
        }
    }

    private static Ingredients ingredientsFor(IRecipeWrapper wrapper) {
        Ingredients ingredients = INGREDIENTS_CACHE.get(wrapper);
        if (ingredients != null) {
            return ingredients;
        }
        ingredients = new Ingredients();
        wrapper.getIngredients(ingredients);
        if (INGREDIENTS_CACHE.size() >= INGREDIENTS_CACHE_LIMIT) {
            INGREDIENTS_CACHE.clear();
        }
        INGREDIENTS_CACHE.put(wrapper, ingredients);
        return ingredients;
    }

    @SuppressWarnings({"rawtypes", "unchecked"})
    static Set<String> deriveVisibleOutputUids(IRecipeWrapper wrapper) {
        if (wrapper == null || RecipeGate.isBypassAll()) {
            return Collections.emptySet();
        }
        try {
            Ingredients ingredients = ingredientsFor(wrapper);

            boolean hasInputSlot = false;
            for (IIngredientType type : typesOf(ingredients, true)) {
                for (List slot : slotLists(ingredients, type, true)) {
                    if (slot == null || slot.isEmpty()) {
                        continue;
                    }
                    boolean sawCandidate = false;
                    boolean satisfied = false;
                    for (Object candidate : slot) {
                        if (candidate == null) {
                            continue;
                        }
                        sawCandidate = true;
                        if (isCandidateSatisfiedForDerivation(candidate)) {
                            satisfied = true;
                            break;
                        }
                    }
                    if (!sawCandidate) {
                        continue;
                    }
                    if (!satisfied) {
                        return Collections.emptySet();
                    }
                    hasInputSlot = true;
                }
            }
            if (!hasInputSlot) {
                return Collections.emptySet();
            }

            Set<String> outputs = new LinkedHashSet<>();
            for (IIngredientType type : typesOf(ingredients, false)) {
                for (List slot : slotLists(ingredients, type, false)) {
                    if (slot == null) {
                        continue;
                    }
                    for (Object output : slot) {
                        if (output == null || output instanceof ItemStack
                                && ((ItemStack) output).isEmpty()) {
                            continue;
                        }
                        outputs.addAll(uidsFor(output));
                    }
                }
            }
            return outputs;
        } catch (Throwable t) {
            JeiAdvancement.LOGGER.debug(
                    "[JEI Advancement] Failed to derive recipe output visibility", t);
            return Collections.emptySet();
        }
    }

    private static boolean isCandidateSatisfiedForDerivation(Object candidate) {
        return candidate != null
                && !RecipeGate.isBypassAll()
                && !uidsFor(candidate).isEmpty()
                && isCandidateVisible(candidate);
    }

    @SuppressWarnings("rawtypes")
    private static boolean computeRecipeVisibilityJeiAligned(Ingredients ingredients) {
        boolean sawInput = false;
        boolean sawItemInput = false;
        boolean anyNonItemInputVisible = false;

        for (IIngredientType type : typesOf(ingredients, true)) {
            for (List slot : slotLists(ingredients, type, true)) {
                if (slot == null || slot.isEmpty()) {

                    continue;
                }
                for (Object alt : slot) {
                    if (alt == null) {
                        continue;
                    }
                    sawInput = true;
                    boolean visible = isCandidateVisible(alt);
                    if (alt instanceof ItemStack) {
                        sawItemInput = true;
                        if (visible) {

                            return true;
                        }
                    } else if (visible) {

                        anyNonItemInputVisible = true;
                    }
                }
            }
        }

        if (sawItemInput) {

            return false;
        }

        boolean sawOutput = false;
        boolean anyOutputVisible = false;
        for (IIngredientType type : typesOf(ingredients, false)) {
            for (List slot : slotLists(ingredients, type, false)) {
                if (slot == null) {
                    continue;
                }
                for (Object alt : slot) {
                    if (alt == null) {
                        continue;
                    }
                    sawOutput = true;
                    if (isCandidateVisible(alt)) {
                        anyOutputVisible = true;
                    }
                }
            }
        }

        if (sawInput) {

            return anyNonItemInputVisible || anyOutputVisible;
        }
        if (sawOutput) {

            return anyOutputVisible;
        }

        return !JeiConfig.isHideZeroIngredientRecipes();
    }

    @SuppressWarnings("rawtypes")
    private static boolean computeRecipeVisibilityAllSlotsRequired(Ingredients ingredients) {
        boolean hasInput = false;
        for (IIngredientType type : typesOf(ingredients, true)) {
            for (List slot : slotLists(ingredients, type, true)) {
                if (slot == null || slot.isEmpty()) {

                    continue;
                }
                hasInput = true;
                if (!isSlotSatisfied(slot)) {
                    return false;
                }
            }
        }
        if (hasInput) {
            return true;
        }

        boolean sawOutput = false;
        for (IIngredientType type : typesOf(ingredients, false)) {
            for (List slot : slotLists(ingredients, type, false)) {
                if (slot == null) {
                    continue;
                }
                for (Object alt : slot) {
                    if (alt == null) {
                        continue;
                    }
                    sawOutput = true;
                    if (isCandidateVisible(alt)) {
                        return true;
                    }
                }
            }
        }
        return !sawOutput && !JeiConfig.isHideZeroIngredientRecipes();
    }

    @SuppressWarnings("rawtypes")
    private static java.util.Collection<IIngredientType> typesOf(Ingredients ingredients, boolean input) {
        Map<IIngredientType, List> map = input
                ? ingredients.getInputIngredients()
                : ingredients.getOutputIngredients();
        if (map == null || map.isEmpty()) {
            return Collections.emptyList();
        }

        return new java.util.ArrayList<>(map.keySet());
    }

    @SuppressWarnings("rawtypes")
    private static List<List> slotLists(Ingredients ingredients, IIngredientType type, boolean input) {
        List<List> slots;
        try {
            slots = input ? ingredients.getInputs(type) : ingredients.getOutputs(type);
        } catch (Throwable ignored) {
            slots = null;
        }
        if (slots != null) {
            return slots;
        }
        Map<IIngredientType, List> flatMap = input
                ? ingredients.getInputIngredients()
                : ingredients.getOutputIngredients();
        List flat = flatMap == null ? null : flatMap.get(type);
        if (flat == null || flat.isEmpty()) {
            return Collections.emptyList();
        }
        return Collections.singletonList(flat);
    }

    @SuppressWarnings("rawtypes")
    private static boolean isSlotSatisfied(List slot) {
        boolean sawCandidate = false;
        for (Object alt : slot) {
            if (alt == null) {
                continue;
            }
            sawCandidate = true;
            if (isCandidateVisible(alt)) {
                return true;
            }
        }

        return !sawCandidate;
    }

    private static boolean isCandidateVisible(Object alt) {
        if (!(alt instanceof ItemStack)) {
            return isIngredientVisible(alt);
        }
        ItemStack stack = (ItemStack) alt;
        if (!isFluidContainer(stack)) {
            return isIngredientVisible(stack);
        }
        Set<String> uids = uidsFor(stack);
        if (uids.isEmpty()) {

            return true;
        }
        for (String uid : uids) {
            if (RecipeGate.isFluidContainerUnlocked(uid)) {
                return true;
            }
        }

        return stack.getMetadata() == OreDictionary.WILDCARD_VALUE
                && isAnyVariantUnlocked(UidResolver.itemWildcardUid(stack));
    }

    private static boolean isFluidContainer(ItemStack stack) {
        if (stack == null || stack.isEmpty()) {
            return false;
        }
        Item item = stack.getItem();
        return item instanceof ItemBucket || item instanceof IFluidHandlerItem;
    }

    public static boolean isCategoryVisible(String categoryUid) {
        if (KnowledgeFreeze.isClientCreative()) {
            return true;
        }
        if (!JeiConfig.isGateEnabled()) {
            return true;
        }
        if (categoryUid == null || ingredientRegistry == null) {
            return true;
        }
        JeiConfig.InfoCategoryPolicy policy = JeiConfig.policyFor(categoryUid);
        if (policy == JeiConfig.InfoCategoryPolicy.ALWAYS_VISIBLE) {
            return true;
        }
        if (policy == JeiConfig.InfoCategoryPolicy.ALWAYS_HIDDEN) {
            return false;
        }
        int version = RecipeGate.version();
        CachedFlag cached = CATEGORY_VISIBILITY.get(categoryUid);
        if (cached != null && cached.version == version) {
            return cached.value;
        }
        boolean visible = computeCategoryVisibility(categoryUid);
        if (RecipeGate.version() == version) {
            CATEGORY_VISIBILITY.put(categoryUid, new CachedFlag(version, visible));
        }
        return visible;
    }

    public static void invalidateCategoryVisibility(String categoryUid) {
        if (categoryUid == null) {
            return;
        }
        CATEGORY_VISIBILITY.remove(categoryUid);
    }

    private static boolean computeCategoryVisibility(String categoryUid) {
        IJeiRuntime rt = runtime;
        if (rt == null) {
            return true;
        }
        try {
            IRecipeRegistry registry = rt.getRecipeRegistry();
            IRecipeCategory category = registry.getRecipeCategory(categoryUid);
            if (category == null) {
                return false;
            }

            List<?> wrappers = registry.getRecipeWrappers(category);
            return VisibilityManager.isRecipeCategoryVisible(wrappers);
        } catch (Throwable t) {
            JeiAdvancement.LOGGER.debug("[JEI Advancement] Failed to evaluate category visibility {}", categoryUid, t);

            return !JeiConfig.isCategoryErrorFailClosed();
        }
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    public static List<IRecipeCategory> filterCategories(List categories) {
        if (categories == null || categories.isEmpty()) {
            return categories;
        }
        if (KnowledgeFreeze.isClientCreative()) {
            return categories;
        }
        if (ingredientRegistry == null) {
            return categories;
        }
        List<IRecipeCategory> filtered = new ArrayList<>(categories.size());
        for (Object o : categories) {
            if (!(o instanceof IRecipeCategory)) {
                continue;
            }
            IRecipeCategory category = (IRecipeCategory) o;
            if (isCategoryVisible(category.getUid())) {
                filtered.add(category);
            }
        }
        return filtered.size() == categories.size() ? categories : filtered;
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    public static List filterCatalysts(List catalysts) {
        if (catalysts == null || catalysts.isEmpty()) {
            return catalysts;
        }
        if (KnowledgeFreeze.isClientCreative() || !JeiConfig.isGateEnabled() || ingredientRegistry == null) {
            return catalysts;
        }
        List<Object> filtered = new ArrayList<>(catalysts.size());
        for (Object catalyst : catalysts) {
            if (isCatalystVisible(catalyst)) {
                filtered.add(catalyst);
            }
        }
        return filtered.size() == catalysts.size() ? catalysts : filtered;
    }

    private static boolean isCatalystVisible(Object catalyst) {
        if (catalyst instanceof ItemStack) {
            return isIngredientVisible(catalyst);
        }
        if (catalyst instanceof Object[]) {
            for (Object o : (Object[]) catalyst) {
                if (o != null && isIngredientVisible(o)) {
                    return true;
                }
            }
            return false;
        }
        if (catalyst instanceof Iterable) {
            boolean saw = false;
            for (Object o : (Iterable) catalyst) {
                if (o == null) {
                    continue;
                }
                saw = true;
                if (isIngredientVisible(o)) {
                    return true;
                }
            }
            return !saw && isIngredientVisible(catalyst);
        }
        return isIngredientVisible(catalyst);
    }

    @SuppressWarnings("rawtypes")
    public static List rawCatalysts(IRecipeCategory category) {
        if (category == null) {
            return null;
        }
        try {
            JeiRuntime runtime = Internal.getRuntime();
            if (runtime == null) {
                return null;
            }
            RecipeRegistry registry = runtime.getRecipeRegistry();
            if (registry == null) {
                return null;
            }
            return registry.getRecipeCatalysts(category, true);
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static void logStartupDiagnostics(final IJeiRuntime jeiRuntime) {
        Thread thread = new Thread(() -> {
            try {
                Thread.sleep(3000L);
            } catch (InterruptedException ignored) {
                Thread.currentThread().interrupt();
            }
            Minecraft.getMinecraft().addScheduledTask(() -> {
                try {
                    int ingredients = jeiRuntime.getIngredientFilter().getFilteredIngredients().size();
                    int categories = jeiRuntime.getRecipeRegistry().getRecipeCategories().size();
                    JeiAdvancement.LOGGER.info(
                            "[JEI Advancement] Gate diagnostics: visibleIngredients={}, visibleCategories={}, unlockedUids={}",
                            ingredients, categories, RecipeGate.unlockedSnapshotView().size());
                    logCatalystDiagnostics(jeiRuntime);

                    CategoryGateAudit.dump("startup");
                } catch (Throwable t) {
                    JeiAdvancement.LOGGER.warn("[JEI Advancement] Gate diagnostics failed", t);
                }
            });
        }, "jeiknowledge-diagnostics");
        thread.setDaemon(true);
        thread.start();
    }

    private static void logCatalystDiagnostics(IJeiRuntime jeiRuntime) {
        try {
            IRecipeCategory crafting = jeiRuntime.getRecipeRegistry().getRecipeCategory(
                    mezz.jei.api.recipe.VanillaRecipeCategoryUid.CRAFTING);
            if (crafting == null) {
                return;
            }
            List catalysts = jeiRuntime.getRecipeRegistry().getRecipeCatalysts(crafting);
            if (catalysts == null || catalysts.isEmpty()) {
                JeiAdvancement.LOGGER.info(
                        "[JEI Advancement][CATCHECK] minecraft:crafting catalysts -> (empty, all filtered)");
                return;
            }
            StringBuilder sb = new StringBuilder();
            for (Object c : catalysts) {
                if (sb.length() > 0) {
                    sb.append(" | ");
                }
                if (c instanceof ItemStack) {
                    ItemStack st = (ItemStack) c;
                    String name = st.getItem() == null || st.getItem().getRegistryName() == null
                            ? "unknown" : st.getItem().getRegistryName().toString();
                    sb.append(name).append('#').append(st.getMetadata())
                            .append(" uid=").append(uidsFor(st))
                            .append(" visible=").append(isIngredientVisible(st));
                } else {
                    sb.append(c == null ? "null" : c.getClass().getName())
                            .append(" uid=").append(c == null ? "[]" : uidsFor(c))
                            .append(" visible=").append(isIngredientVisible(c));
                }
            }
            JeiAdvancement.LOGGER.info("[JEI Advancement][CATCHECK] minecraft:crafting catalysts -> {}", sb);
        } catch (Throwable t) {
            JeiAdvancement.LOGGER.warn("[JEI Advancement][CATCHECK] failed", t);
        }
    }

    private static void startSelfTest(final IJeiRuntime jeiRuntime) {
        Thread thread = new Thread(() -> {
            try {
                Thread.sleep(8000L);
            } catch (InterruptedException ignored) {
                Thread.currentThread().interrupt();
            }
            Minecraft.getMinecraft().addScheduledTask(() -> {
                try {
                    runSelfTest(jeiRuntime);
                } catch (Throwable t) {
                    JeiAdvancement.LOGGER.error("[JEI Advancement][SELFTEST] failed", t);
                }
            });
        }, "jeiknowledge-selftest");
        thread.setDaemon(true);
        thread.start();
    }

    private static void runSelfTest(IJeiRuntime jeiRuntime) {
        RecipeGate.reset();

        int emptyIngredients = jeiRuntime.getIngredientFilter().getFilteredIngredients().size();
        int emptyCategories = jeiRuntime.getRecipeRegistry().getRecipeCategories().size();
        JeiAdvancement.LOGGER.info("[JEI Advancement][SELFTEST] empty knowledge -> ingredients={}, categories={}",
                emptyIngredients, emptyCategories);

        try {
            IRecipeCategory probeCategory =
                    jeiRuntime.getRecipeRegistry().getRecipeCategory(
                            mezz.jei.api.recipe.VanillaRecipeCategoryUid.CRAFTING);
            if (probeCategory != null) {
                List<IRecipeWrapper> probeWrappers =
                        jeiRuntime.getRecipeRegistry().getRecipeWrappers(probeCategory);
                if (!probeWrappers.isEmpty()) {
                    IRecipeWrapper probe = probeWrappers.get(0);
                    JeiAdvancement.LOGGER.info(
                            "[JEI Advancement][SELFTEST][PROBE] ready={}, registry={}, unlocked={}, {}",
                            isReady(), ingredientRegistry != null, isRecipeUnlocked(probe), describeGate(probe));
                }
            }
        } catch (Throwable t) {
            JeiAdvancement.LOGGER.warn("[JEI Advancement][SELFTEST][PROBE] failed", t);
        }

        learnStack(new ItemStack(net.minecraft.init.Blocks.DIRT, 1));
        refreshAfterKnowledgeChange();
        List<Object> dirtList = jeiRuntime.getIngredientFilter().getFilteredIngredients();
        boolean dirtVisible = false;
        net.minecraft.item.Item dirtItem = net.minecraft.item.Item.getItemFromBlock(net.minecraft.init.Blocks.DIRT);
        for (Object o : dirtList) {
            if (o instanceof ItemStack && ((ItemStack) o).getItem() == dirtItem) {
                dirtVisible = true;
                break;
            }
        }
        JeiAdvancement.LOGGER.info("[JEI Advancement][SELFTEST] after learning dirt -> ingredients={}, dirtVisible={}",
                dirtList.size(), dirtVisible);

        learnStack(new ItemStack(net.minecraft.init.Blocks.PLANKS, 1));
        refreshAfterKnowledgeChange();
        int plankIngredients = jeiRuntime.getIngredientFilter().getFilteredIngredients().size();
        List<IRecipeCategory> categories = jeiRuntime.getRecipeRegistry().getRecipeCategories();
        IRecipeCategory craftingCategory =
                jeiRuntime.getRecipeRegistry().getRecipeCategory(
                        mezz.jei.api.recipe.VanillaRecipeCategoryUid.CRAFTING);
        JeiAdvancement.LOGGER.info(
                "[JEI Advancement][SELFTEST] raw crafting category={}, wrappers={}, plates={}",
                craftingCategory == null ? "null" : craftingCategory.getUid(),
                craftingCategory == null ? -1
                        : jeiRuntime.getRecipeRegistry().getRecipeWrappers(craftingCategory).size(),
                craftingCategory == null ? -1
                        : jeiRuntime.getRecipeRegistry().getRecipeCatalysts(craftingCategory).size());
        if (DEBUG_GATE && craftingCategory != null) {
            List<IRecipeWrapper> visibleCrafting =
                    jeiRuntime.getRecipeRegistry().getRecipeWrappers(craftingCategory);
            int shown = 0;
            for (IRecipeWrapper w : visibleCrafting) {
                JeiAdvancement.LOGGER.info("[JEI Advancement][SELFTEST][VISIBLE] {}", describeGate(w));
                if (++shown >= 8) {
                    break;
                }
            }
        }
        int craftingRecipes = 0;
        for (IRecipeCategory category : categories) {
            int visibleRecipes = jeiRuntime.getRecipeRegistry().getRecipeWrappers(category).size();
            JeiAdvancement.LOGGER.info("[JEI Advancement][SELFTEST]   category {} -> {} visible recipe(s)",
                    category.getUid(), visibleRecipes);
            if (mezz.jei.api.recipe.VanillaRecipeCategoryUid.CRAFTING.equals(category.getUid())) {
                craftingRecipes = visibleRecipes;
            }
        }
        JeiAdvancement.LOGGER.info(
                "[JEI Advancement][SELFTEST] after learning planks -> ingredients={}, categories={}, craftingRecipes={}",
                plankIngredients, categories.size(), craftingRecipes);

        logSpecialItemFoci();

        RecipeGate.reset();
        PENDING_UIDS.clear();
        LEARNED_SIGNATURES.clear();
        JeiAdvancement.LOGGER.info("[JEI Advancement][SELFTEST] done; knowledge reset.");
    }

    private static void logSpecialItemFoci() {
        try {
            ItemStack waterBucket = new ItemStack(net.minecraft.init.Items.WATER_BUCKET);
            learnStack(waterBucket);
            String bucketId = identityUid(waterBucket);
            KnowledgeEntry bucketEntry = KnowledgeRegistry.getByUid(bucketId);
            Set<String> fluidFoci = bucketEntry == null
                    ? Collections.emptySet() : bucketEntry.getFoci(ItemFocusKind.FLUID);
            String fluidUid = fluidFoci.isEmpty() ? null : fluidFoci.iterator().next();
            JeiAdvancement.LOGGER.info(
                    "[JEI Advancement][SELFTEST][FOCUS] waterBucket identity={}, foci={}, "
                            + "fluidDimension={}, fluidUid={} unlocked={}",
                    bucketId, bucketEntry == null ? "null" : bucketEntry.getFoci(),
                    fluidFoci.isEmpty() ? "null" : fluidFoci,
                    fluidUid, RecipeGate.isUnlocked(fluidUid));

            JeiAdvancement.LOGGER.info(
                    "[JEI Advancement][SELFTEST][MAP] waterBucket heiItem({})={}, heiFluid({})={}",
                    bucketId, JeiEntryIndex.contains(bucketId),
                    fluidUid, JeiEntryIndex.contains(ItemFocusKind.FLUID, fluidUid));
        } catch (Throwable t) {
            JeiAdvancement.LOGGER.warn("[JEI Advancement][SELFTEST][FOCUS] water bucket probe failed", t);
        }
        try {
            ItemStack book = new ItemStack(net.minecraft.init.Items.ENCHANTED_BOOK);
            net.minecraft.item.ItemEnchantedBook.addEnchantment(book,
                    new net.minecraft.enchantment.EnchantmentData(
                            net.minecraft.init.Enchantments.SHARPNESS, 1));
            learnStack(book);
            String bookId = identityUid(book);
            KnowledgeEntry bookEntry = KnowledgeRegistry.getByUid(bookId);

            Set<String> enchantFoci = bookEntry == null
                    ? Collections.emptySet() : bookEntry.getFoci(ItemFocusKind.ENCHANTMENT);
            String enchantUid = enchantFoci.isEmpty() ? null : enchantFoci.iterator().next();
            JeiAdvancement.LOGGER.info(
                    "[JEI Advancement][SELFTEST][FOCUS] enchantedBook identity={}, foci={}, "
                            + "enchantDimension={}, enchantUid={} unlocked={}",
                    bookId, bookEntry == null ? "null" : bookEntry.getFoci(),
                    enchantFoci.isEmpty() ? "null" : enchantFoci,
                    enchantUid, RecipeGate.isUnlocked(enchantUid));
            JeiAdvancement.LOGGER.info(
                    "[JEI Advancement][SELFTEST][MAP] enchantedBook heiItem({})={}, heiEnchant({})={}",
                    bookId, JeiEntryIndex.contains(bookId),
                    enchantUid, JeiEntryIndex.contains(ItemFocusKind.ENCHANTMENT, enchantUid));
        } catch (Throwable t) {
            JeiAdvancement.LOGGER.warn("[JEI Advancement][SELFTEST][FOCUS] enchanted book probe failed", t);
        }
        JeiAdvancement.LOGGER.info("[JEI Advancement][SELFTEST][FOCUS] dimension counts={}",
                KnowledgeRegistry.getDimensionCounts());

        JeiAdvancement.LOGGER.info("[JEI Advancement][SELFTEST][MAP] index={}, entries={}, unmatched={}",
                JeiEntryIndex.summary(), KnowledgeRegistry.size(),
                JeiEntryIndex.unmatched(KnowledgeRegistry.getAllEntries()));
    }
}
