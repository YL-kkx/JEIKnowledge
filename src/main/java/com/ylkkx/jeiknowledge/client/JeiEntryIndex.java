package com.ylkkx.jeiknowledge.client;

import com.ylkkx.jeiknowledge.JeiAdvancement;
import com.ylkkx.jeiknowledge.knowledge.KnowledgeEntry;
import com.ylkkx.jeiknowledge.knowledge.focus.ItemFocusKind;

import mezz.jei.api.ingredients.IIngredientHelper;
import mezz.jei.api.ingredients.IIngredientRegistry;
import mezz.jei.api.ingredients.VanillaTypes;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

@SideOnly(Side.CLIENT)
public final class JeiEntryIndex {

    private static final Set<String> ITEM_ENTRIES = Collections.emptySet();
    private static final Set<String> FLUID_ENTRIES = Collections.emptySet();
    private static final Set<String> ENCHANT_ENTRIES = Collections.emptySet();

    private static volatile Set<String> itemEntries = ITEM_ENTRIES;

    private static volatile Set<String> fluidEntries = FLUID_ENTRIES;

    private static volatile Set<String> enchantEntries = ENCHANT_ENTRIES;

    private static volatile boolean built;

    private static final Set<String> REPORTED = Collections.newSetFromMap(
            new ConcurrentHashMap<String, Boolean>());

    private static final int REPORTED_LIMIT = 4096;

    private JeiEntryIndex() {
    }

    public static synchronized void rebuild(IIngredientRegistry registry) {
        if (registry == null) {
            return;
        }
        try {
            Set<String> items = collect(registry, VanillaTypes.ITEM);
            Set<String> fluids = collect(registry, VanillaTypes.FLUID);
            Set<String> enchants = collect(registry, enchantType());
            itemEntries = Collections.unmodifiableSet(items);
            fluidEntries = Collections.unmodifiableSet(fluids);
            enchantEntries = Collections.unmodifiableSet(enchants);
            built = true;
            REPORTED.clear();
            JeiAdvancement.LOGGER.info(
                    "[JEI Advancement][MAP] JEI entry index built: items={}, fluids={}, enchantments={}",
                    items.size(), fluids.size(), enchants.size());
        } catch (Throwable t) {
            built = false;
            JeiAdvancement.LOGGER.warn("[JEI Advancement][MAP] Failed to build JEI entry index", t);
        }
    }

    @SuppressWarnings({"unchecked", "rawtypes", "deprecation"})
    private static Set<String> collect(IIngredientRegistry registry,
                                       mezz.jei.api.recipe.IIngredientType<?> type) {
        Set<String> uids = new LinkedHashSet<>();
        Collection ingredients = registry.getAllIngredients((mezz.jei.api.recipe.IIngredientType) type);
        if (ingredients == null || ingredients.isEmpty()) {
            return uids;
        }
        IIngredientHelper helper = registry.getIngredientHelper(
                (mezz.jei.api.recipe.IIngredientType) type);
        if (helper == null) {
            return uids;
        }
        for (Object ingredient : ingredients) {
            if (ingredient == null) {
                continue;
            }
            try {
                String uid = helper.getUniqueId(ingredient);
                if (uid != null && !uid.isEmpty()) {
                    uids.add(uid);
                }
            } catch (Throwable ignored) {

            }
        }
        return uids;
    }

    @SuppressWarnings("deprecation")
    private static mezz.jei.api.recipe.IIngredientType<net.minecraft.enchantment.EnchantmentData> enchantType() {
        return VanillaTypes.ENCHANT;
    }

    public static boolean isBuilt() {
        return built;
    }

    public static boolean contains(String uid) {
        if (uid == null || uid.isEmpty()) {
            return false;
        }
        ItemFocusKind kind = kindOf(uid);
        if (kind != null) {
            return contains(kind, uid);
        }
        return itemEntries.contains(uid);
    }

    public static boolean contains(ItemFocusKind kind, String uid) {
        if (kind == null || uid == null || uid.isEmpty()) {
            return false;
        }
        switch (kind) {
            case FLUID:
                return fluidEntries.contains(uid);
            case ENCHANTMENT:
                return enchantEntries.contains(uid);
            case ENTITY:
            default:

                return false;
        }
    }

    public static ItemFocusKind kindOf(String uid) {
        if (uid == null || uid.isEmpty()) {
            return null;
        }
        for (ItemFocusKind kind : ItemFocusKind.values()) {
            if (kind.matches(uid)) {
                return kind;
            }
        }
        return null;
    }

    public static boolean verify(KnowledgeEntry entry) {
        if (!built || entry == null) {
            return true;
        }
        boolean ok = true;
        String primary = entry.getUid();

        if (kindOf(primary) != null || !itemEntries.contains(primary)) {
            ok = false;
            report(entry, primary, null, "item");
        }
        for (String focus : entry.getFoci()) {
            if (focus == null || focus.equals(primary)) {
                continue;
            }
            ItemFocusKind kind = kindOf(focus);
            if (kind == ItemFocusKind.ENTITY) {
                continue;
            }
            if (kind == null) {

                if (!itemEntries.contains(focus)) {
                    ok = false;
                    report(entry, focus, null, "item");
                }
                continue;
            }
            if (!contains(kind, focus)) {
                ok = false;
                report(entry, focus, kind, kind.name().toLowerCase());
            }
        }
        return ok;
    }

    private static void report(KnowledgeEntry entry, String uid,
                               ItemFocusKind kind, String dimension) {
        String key = entry.getKnowledgeId() + '|' + uid;
        if (!REPORTED.add(key)) {
            return;
        }
        if (REPORTED.size() > REPORTED_LIMIT) {
            REPORTED.clear();
        }
        JeiAdvancement.LOGGER.warn(
                "[JEI Advancement][MAP] knowledge entry '{}' -> {} uid '{}' has no matching JEI entry "
                        + "(kind={}, display='{}')",
                entry.getKnowledgeId(), dimension, uid,
                kind == null ? "-" : kind.name(), entry.getDisplayName());
    }

    public static Set<String> unmatched(Collection<KnowledgeEntry> entries) {
        Set<String> result = new LinkedHashSet<>();
        if (!built || entries == null) {
            return result;
        }
        for (KnowledgeEntry entry : entries) {
            if (entry == null) {
                continue;
            }
            if (kindOf(entry.getUid()) != null || !itemEntries.contains(entry.getUid())) {
                result.add(entry.getUid());
            }
        }
        return result;
    }

    public static String summary() {
        if (!built) {
            return "not-built";
        }
        return "items=" + itemEntries.size()
                + ", fluids=" + fluidEntries.size()
                + ", enchants=" + enchantEntries.size();
    }

    public static synchronized void clear() {
        itemEntries = ITEM_ENTRIES;
        fluidEntries = FLUID_ENTRIES;
        enchantEntries = ENCHANT_ENTRIES;
        built = false;
        REPORTED.clear();
    }

    public static void rebuildIfEmpty(IIngredientRegistry registry) {
        if (!built) {
            rebuild(registry);
        }
    }
}
