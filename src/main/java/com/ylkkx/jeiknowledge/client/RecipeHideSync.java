package com.ylkkx.jeiknowledge.client;

import com.ylkkx.jeiknowledge.JeiAdvancement;
import com.ylkkx.jeiknowledge.config.JeiConfig;
import com.ylkkx.jeiknowledge.gate.RecipeGate;
import com.ylkkx.jeiknowledge.mixin.RecipeMapAccessor;
import com.ylkkx.jeiknowledge.mixin.RecipeRegistryAccessor;

import mezz.jei.api.IJeiRuntime;
import mezz.jei.api.recipe.IRecipeCategory;
import mezz.jei.api.recipe.IRecipeWrapper;
import mezz.jei.collect.Table;
import mezz.jei.recipes.RecipeMap;
import mezz.jei.recipes.RecipeRegistry;

import com.google.common.collect.ImmutableTable;

import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

public final class RecipeHideSync {

    private static final Map<String, Set<IRecipeWrapper>> UID_TO_WRAPPERS = new HashMap<>();

    private static final Map<IRecipeWrapper, Set<String>> WRAPPER_CATEGORIES = new IdentityHashMap<>();

    private static final Set<IRecipeWrapper> ALL_WRAPPERS = Collections.newSetFromMap(new IdentityHashMap<>());

    private static final Set<IRecipeWrapper> ZERO_UID_WRAPPERS = Collections.newSetFromMap(new IdentityHashMap<>());

    private static volatile Set<String> derivedOutputUids = Collections.emptySet();

    private static Set<String> derivedKnowledge = Collections.emptySet();

    private static final Set<String> PENDING_DELTA_UIDS = new HashSet<>();

    private static final Set<IRecipeWrapper> DERIVED_SATISFIED =
            Collections.newSetFromMap(new IdentityHashMap<>());

    private static final Map<IRecipeWrapper, Integer> DERIVED_UNSATISFIED = new IdentityHashMap<>();

    private static volatile int DERIVED_GENERATION;

    private static final Object PENDING_LOCK = new Object();

    private static final Set<String> PENDING_DERIVED_ADDED = new HashSet<>();

    private static final Set<String> PENDING_HIDE_ADDED = new HashSet<>();

    private static Set<String> lastUnlocked = Collections.emptySet();
    private static volatile boolean indexed;
    private static volatile boolean active;

    private static volatile boolean indexing;

    private static volatile boolean forceFullSync;
    private static IJeiRuntime runtime;

    private RecipeHideSync() {
    }

    public static boolean isActive() {
        return active;
    }

    public static boolean isIndexedWrapper(IRecipeWrapper wrapper) {
        return wrapper != null && ALL_WRAPPERS.contains(wrapper);
    }

    public static boolean isIndexing() {
        return indexing;
    }

    public static void rebuildAndSync(IJeiRuntime jeiRuntime) {
        runtime = jeiRuntime;
        active = false;

        unhideAll();
        indexed = false;
        clearIndex();
        clearDerivedState();

        try {
            RecipeRegistry registry = registryOf(jeiRuntime);
            if (registry == null) {
                return;
            }
            RecipeRegistryAccessor accessor = (RecipeRegistryAccessor) (Object) registry;
            indexMap(accessor.jeiknowledge$getInputMap());
            indexMap(accessor.jeiknowledge$getOutputMap());

            collectUnindexed(registry);
            indexed = true;
            refreshDerivedOutputs();
            if (JeiConfig.isUseOfficialRecipeHiding()) {
                applyAll(registry);
                active = true;
                JeiAdvancement.LOGGER.info(
                        "[JEI Advancement] 官方配方隐藏已启用：{} 条配方，{} 个 uid 索引",
                        ALL_WRAPPERS.size(), UID_TO_WRAPPERS.size());
            }
        } catch (Throwable t) {
            active = false;
            indexed = false;
            clearDerivedState();
            JeiAdvancement.LOGGER.warn(
                    "[JEI Advancement] 构建配方反查索引失败，回退到查询期过滤", t);
        }
    }

    public static void markFullResync() {
        forceFullSync = true;
    }

    static boolean isDerivedOutputVisible(Set<String> uids) {
        if (uids == null || uids.isEmpty()) {
            return false;
        }
        Set<String> snapshot = derivedOutputUids;
        for (String uid : uids) {
            if (snapshot.contains(uid)) {
                return true;
            }
        }
        return false;
    }

    static boolean isDerivedOutputVariantVisible(String baseUid) {
        if (baseUid == null || baseUid.isEmpty()) {
            return false;
        }
        for (String uid : derivedOutputUids) {
            if (uid.length() > baseUid.length()
                    && uid.startsWith(baseUid)
                    && uid.charAt(baseUid.length()) == ':') {
                return true;
            }
        }
        return false;
    }

    static void noteAddedUids(Collection<String> added) {
        if (added == null || added.isEmpty() || RecipeGate.isBypassAll()) {
            return;
        }
        synchronized (PENDING_LOCK) {
            PENDING_DERIVED_ADDED.addAll(added);
            PENDING_HIDE_ADDED.addAll(added);
        }
        bumpDerivedGeneration();
    }

    private static void bumpDerivedGeneration() {
        synchronized (PENDING_LOCK) {
            if (DERIVED_GENERATION == Integer.MAX_VALUE) {

                DERIVED_UNSATISFIED.clear();
                DERIVED_GENERATION = 0;
            }
            DERIVED_GENERATION++;
        }
    }

    private static Set<String> drainPendingAdded(Set<String> pending) {
        synchronized (PENDING_LOCK) {
            if (pending.isEmpty()) {
                return Collections.emptySet();
            }
            Set<String> drained = new HashSet<>(pending);
            pending.clear();
            return drained;
        }
    }

    static boolean refreshDerivedOutputs() {
        return refreshDerivedOutputs(drainPendingAdded(PENDING_DERIVED_ADDED));
    }

    private static boolean refreshDerivedOutputs(Collection<String> addedHint) {
        if (!indexed || RecipeGate.isBypassAll()) {
            return false;
        }

        Set<String> now = RecipeGate.unlockedSnapshotView();
        if (derivedKnowledge.isEmpty() && now.isEmpty()) {

            return false;
        }
        if (now == derivedKnowledge || now.equals(derivedKnowledge)) {

            return false;
        }

        boolean fullRebuild = !now.containsAll(derivedKnowledge);
        Collection<String> added = Collections.emptyList();
        if (!fullRebuild) {
            added = addedHint != null && !addedHint.isEmpty()
                    ? addedHint
                    : newSince(now, derivedKnowledge);
            if (!added.isEmpty()) {

                bumpDerivedGeneration();
            }
        } else if (!derivedKnowledge.containsAll(now)) {

            bumpDerivedGeneration();
        }

        Set<String> next = fullRebuild
                ? new HashSet<>()
                : new HashSet<>(derivedOutputUids);
        if (fullRebuild) {

            DERIVED_SATISFIED.clear();
        }

        Collection<IRecipeWrapper> candidates;
        if (fullRebuild) {
            candidates = ALL_WRAPPERS;
        } else {
            Set<IRecipeWrapper> affected = Collections.newSetFromMap(new IdentityHashMap<>());
            for (String uid : added) {
                Set<IRecipeWrapper> bucket = UID_TO_WRAPPERS.get(uid);
                if (bucket != null) {
                    affected.addAll(bucket);
                }
            }
            candidates = affected;
        }

        int generation = DERIVED_GENERATION;
        for (IRecipeWrapper wrapper : candidates) {
            if (DERIVED_SATISFIED.contains(wrapper)) {
                continue;
            }
            Integer failedAt = DERIVED_UNSATISFIED.get(wrapper);
            if (failedAt != null && failedAt.intValue() == generation) {

                continue;
            }
            Set<String> outputs = KnowledgeClient.deriveVisibleOutputUids(wrapper);
            if (outputs.isEmpty()) {
                DERIVED_UNSATISFIED.put(wrapper, generation);
                continue;
            }
            DERIVED_UNSATISFIED.remove(wrapper);
            DERIVED_SATISFIED.add(wrapper);
            next.addAll(outputs);
        }
        derivedKnowledge = now;
        if (next.equals(derivedOutputUids)) {
            return false;
        }

        Set<String> delta = new HashSet<>();
        for (String uid : next) {
            if (!derivedOutputUids.contains(uid)) {
                delta.add(uid);
            }
        }
        for (String uid : derivedOutputUids) {
            if (!next.contains(uid)) {
                delta.add(uid);
            }
        }
        if (!delta.isEmpty()) {
            synchronized (PENDING_LOCK) {
                PENDING_DELTA_UIDS.addAll(delta);
            }
        }
        derivedOutputUids = Collections.unmodifiableSet(next);
        return true;
    }

    static Set<String> drainDerivedDeltaUids() {
        synchronized (PENDING_LOCK) {
            if (PENDING_DELTA_UIDS.isEmpty()) {
                return Collections.emptySet();
            }
            Set<String> drained = new HashSet<>(PENDING_DELTA_UIDS);
            PENDING_DELTA_UIDS.clear();
            return drained;
        }
    }

    private static Set<String> newSince(Set<String> now, Set<String> before) {
        Set<String> added = new HashSet<>();
        for (String uid : now) {
            if (!before.contains(uid)) {
                added.add(uid);
            }
        }
        return added;
    }

    private static void clearDerivedState() {
        derivedOutputUids = Collections.emptySet();
        derivedKnowledge = Collections.emptySet();
        DERIVED_SATISFIED.clear();
        DERIVED_UNSATISFIED.clear();
        synchronized (PENDING_LOCK) {
            PENDING_DERIVED_ADDED.clear();
            PENDING_HIDE_ADDED.clear();
            PENDING_DELTA_UIDS.clear();
        }
    }

    public static void onKnowledgeChanged() {
        long startedAt = System.nanoTime();
        try {
            doOnKnowledgeChanged();
        } finally {
            long elapsedMs = (System.nanoTime() - startedAt) / 1_000_000L;
            if (elapsedMs >= 30L) {
                JeiAdvancement.LOGGER.warn(
                        "[JEI Advancement] RecipeHideSync.onKnowledgeChanged took {} ms", elapsedMs);
            }
        }
    }

    private static void doOnKnowledgeChanged() {
        if (!active || !indexed) {
            return;
        }
        RecipeRegistry registry = registryOf(runtime);
        if (registry == null) {
            return;
        }
        if (forceFullSync) {
            forceFullSync = false;
            applyAll(registry);
            return;
        }
        Set<String> now = RecipeGate.unlockedSnapshotView();
        if (now == lastUnlocked || now.equals(lastUnlocked)) {
            return;
        }

        if (now.size() < lastUnlocked.size()) {
            applyAll(registry);
            return;
        }
        Set<String> added = drainPendingAdded(PENDING_HIDE_ADDED);
        if (added.isEmpty()) {

            added = newSince(now, lastUnlocked);
        }
        unhideAffected(registry, added);
        lastUnlocked = now;
    }

    public static void onRecipeAdded(IRecipeWrapper wrapper, IRecipeCategory category) {
        if (!indexed || wrapper == null || category == null) {
            return;
        }
        String categoryUid = category.getUid();
        if (categoryUid == null) {
            return;
        }
        synchronized (ALL_WRAPPERS) {
            boolean firstTime = ALL_WRAPPERS.add(wrapper);
            Set<String> categories = WRAPPER_CATEGORIES.get(wrapper);
            if (categories == null) {
                categories = new HashSet<>();
                WRAPPER_CATEGORIES.put(wrapper, categories);
            }
            categories.add(categoryUid);
            if (firstTime) {
                indexWrapperUids(wrapper);
            }
        }
        if (!RecipeGate.isBypassAll() && !DERIVED_SATISFIED.contains(wrapper)) {
            int generation = DERIVED_GENERATION;
            Integer failedAt = DERIVED_UNSATISFIED.get(wrapper);
            if (failedAt == null || failedAt.intValue() != generation) {
                Set<String> outputs = KnowledgeClient.deriveVisibleOutputUids(wrapper);
                if (outputs.isEmpty()) {
                    DERIVED_UNSATISFIED.put(wrapper, generation);
                } else {
                    DERIVED_UNSATISFIED.remove(wrapper);
                    DERIVED_SATISFIED.add(wrapper);
                    Set<String> next = new HashSet<>(derivedOutputUids);
                    if (next.addAll(outputs)) {
                        derivedOutputUids = Collections.unmodifiableSet(next);
                        synchronized (PENDING_LOCK) {
                            PENDING_DELTA_UIDS.addAll(outputs);
                        }
                        KnowledgeClient.refreshAfterKnowledgeChange();
                    }
                }
            }
        }
        if (!active) {

            return;
        }
        RecipeRegistry registry = registryOf(runtime);
        if (registry == null) {
            return;
        }
        hide(registry, wrapper);
        boolean alwaysVisible = false;
        Set<String> categories = WRAPPER_CATEGORIES.get(wrapper);
        if (categories != null) {
            for (String uid : categories) {
                if (JeiConfig.policyFor(uid) == JeiConfig.InfoCategoryPolicy.ALWAYS_VISIBLE) {
                    alwaysVisible = true;
                    break;
                }
            }
        }
        if (alwaysVisible) {
            unhide(registry, wrapper);
            return;
        }
        if (!HIDDEN.contains(wrapper)) {

            return;
        }
        try {
            if (KnowledgeClient.isRecipeVisibleForSync(wrapper)) {
                unhide(registry, wrapper);
            }
        } catch (Throwable t) {
            JeiAdvancement.LOGGER.debug(
                    "[JEI Advancement] 判定动态注册配方可见性失败，跳过：{}", t.toString());
        }
    }

    @SuppressWarnings("rawtypes")
    private static void indexWrapperUids(IRecipeWrapper wrapper) {
        try {
            mezz.jei.ingredients.Ingredients ingredients = new mezz.jei.ingredients.Ingredients();
            wrapper.getIngredients(ingredients);
            indexFlatMap(ingredients.getInputIngredients(), wrapper);
            indexFlatMap(ingredients.getOutputIngredients(), wrapper);
        } catch (Throwable t) {

        }
    }

    @SuppressWarnings("rawtypes")
    private static void indexFlatMap(java.util.Map map, IRecipeWrapper wrapper) {
        if (map == null || map.isEmpty()) {
            return;
        }
        for (Object value : map.values()) {
            if (!(value instanceof List)) {
                continue;
            }
            for (Object ingredient : (List) value) {
                if (ingredient == null) {
                    continue;
                }
                for (String uid : KnowledgeClient.uidsFor(ingredient)) {
                    if (uid == null || uid.isEmpty()) {
                        continue;
                    }
                    Set<IRecipeWrapper> bucket = UID_TO_WRAPPERS.get(uid);
                    if (bucket == null) {
                        bucket = Collections.newSetFromMap(new IdentityHashMap<>());
                        UID_TO_WRAPPERS.put(uid, bucket);
                    }
                    bucket.add(wrapper);
                }
            }
        }
    }

    public static void onBypassChanged(boolean bypass) {
        if (bypass) {

            clearDerivedState();
        }
        if (!indexed) {
            return;
        }
        RecipeRegistry registry = registryOf(runtime);
        if (registry == null) {
            return;
        }
        if (bypass) {
            for (IRecipeWrapper wrapper : ALL_WRAPPERS) {
                unhide(registry, wrapper);
            }
        } else {
            applyAll(registry);
        }
    }

    public static void onConfigChanged() {
        if (!JeiConfig.isUseOfficialRecipeHiding()) {
            unhideAll();
            active = false;
            return;
        }
        if (!active && runtime != null) {
            rebuildAndSync(runtime);
        }
    }

    public static void reset() {
        unhideAll();
        active = false;
        indexed = false;
        runtime = null;
        lastUnlocked = Collections.emptySet();
        forceFullSync = false;
        clearDerivedState();
        clearIndex();
    }

    private static final Set<IRecipeWrapper> HIDDEN =
            Collections.newSetFromMap(new IdentityHashMap<>());

    private static void applyAll(RecipeRegistry registry) {

        drainPendingAdded(PENDING_HIDE_ADDED);
        HIDDEN.clear();
        for (IRecipeWrapper wrapper : ALL_WRAPPERS) {
            hide(registry, wrapper);
        }

        if (!JeiConfig.isHideZeroIngredientRecipes()) {
            for (IRecipeWrapper wrapper : ZERO_UID_WRAPPERS) {
                unhide(registry, wrapper);
            }
        }

        for (IRecipeWrapper wrapper : ALL_WRAPPERS) {
            Set<String> categories = WRAPPER_CATEGORIES.get(wrapper);
            if (categories == null) {
                continue;
            }
            for (String categoryUid : categories) {
                if (JeiConfig.policyFor(categoryUid) == JeiConfig.InfoCategoryPolicy.ALWAYS_VISIBLE) {
                    unhide(registry, wrapper);
                    break;
                }
            }
        }
        Set<String> unlocked = RecipeGate.unlockedSnapshotView();
        unhideAffected(registry, unlocked);
        lastUnlocked = unlocked;
    }

    private static void unhideAffected(RecipeRegistry registry, Collection<String> uids) {
        if (uids.isEmpty()) {
            return;
        }
        Set<IRecipeWrapper> candidates = Collections.newSetFromMap(new IdentityHashMap<>());
        for (String uid : uids) {
            Set<IRecipeWrapper> bucket = UID_TO_WRAPPERS.get(uid);
            if (bucket != null) {
                candidates.addAll(bucket);
            }
        }
        for (IRecipeWrapper wrapper : candidates) {
            if (!HIDDEN.contains(wrapper)) {

                continue;
            }
            try {
                if (KnowledgeClient.isRecipeVisibleForSync(wrapper)) {
                    unhide(registry, wrapper);
                }
            } catch (Throwable t) {
                JeiAdvancement.LOGGER.debug(
                        "[JEI Advancement] 判定配方可见性失败，跳过：{}", t.toString());
            }
        }
    }

    private static void hide(RecipeRegistry registry, IRecipeWrapper wrapper) {
        Set<String> categories = WRAPPER_CATEGORIES.get(wrapper);
        if (categories == null || categories.isEmpty()) {
            return;
        }
        for (String categoryUid : categories) {
            try {
                registry.hideRecipe(wrapper, categoryUid);
                HIDDEN.add(wrapper);
            } catch (Throwable t) {
                JeiAdvancement.LOGGER.debug("[JEI Advancement] hideRecipe 失败：{}", t.toString());
            }
        }
    }

    private static void unhide(RecipeRegistry registry, IRecipeWrapper wrapper) {
        Set<String> categories = WRAPPER_CATEGORIES.get(wrapper);
        if (categories == null || categories.isEmpty()) {
            return;
        }
        for (String categoryUid : categories) {
            try {
                registry.unhideRecipe(wrapper, categoryUid);
                HIDDEN.remove(wrapper);
            } catch (Throwable t) {
                JeiAdvancement.LOGGER.debug("[JEI Advancement] unhideRecipe 失败：{}", t.toString());
            }
        }
    }

    private static void unhideAll() {
        RecipeRegistry registry = registryOf(runtime);
        if (registry == null || !indexed) {
            return;
        }
        for (IRecipeWrapper wrapper : ALL_WRAPPERS) {
            unhide(registry, wrapper);
        }
    }

    private static RecipeRegistry registryOf(IJeiRuntime jeiRuntime) {
        if (jeiRuntime == null) {
            return null;
        }
        Object registry = jeiRuntime.getRecipeRegistry();
        return registry instanceof RecipeRegistry ? (RecipeRegistry) registry : null;
    }

    @SuppressWarnings("unchecked")
    private static void indexMap(RecipeMap recipeMap) {
        if (recipeMap == null) {
            return;
        }
        Table<IRecipeCategory, String, List<IRecipeWrapper>> table =
                ((RecipeMapAccessor) (Object) recipeMap).jeiknowledge$getWrapperTable();
        if (table == null) {
            return;
        }
        // Table.rowKeySet() 是 HEI 独有方法，原版 JEI 的 Table 只有 toImmutable()，
        // 这里统一走 toImmutable().rowKeySet()，两套环境都能编译/运行。
        ImmutableTable<IRecipeCategory, String, List<IRecipeWrapper>> immutableTable = table.toImmutable();
        for (IRecipeCategory category : immutableTable.rowKeySet()) {
            String categoryUid = category == null ? null : category.getUid();
            Map<String, List<IRecipeWrapper>> row = table.getRow(category);
            if (row == null) {
                continue;
            }
            for (Map.Entry<String, List<IRecipeWrapper>> entry : row.entrySet()) {
                String uid = entry.getKey();
                List<IRecipeWrapper> wrappers = entry.getValue();
                if (uid == null || wrappers == null || wrappers.isEmpty()) {
                    continue;
                }
                Set<IRecipeWrapper> bucket = UID_TO_WRAPPERS.get(uid);
                if (bucket == null) {
                    bucket = Collections.newSetFromMap(new IdentityHashMap<>());
                    UID_TO_WRAPPERS.put(uid, bucket);
                }
                for (IRecipeWrapper wrapper : wrappers) {
                    if (wrapper == null) {
                        continue;
                    }
                    bucket.add(wrapper);
                    ALL_WRAPPERS.add(wrapper);
                    if (categoryUid != null) {
                        Set<String> categories = WRAPPER_CATEGORIES.get(wrapper);
                        if (categories == null) {
                            categories = new HashSet<>();
                            WRAPPER_CATEGORIES.put(wrapper, categories);
                        }
                        categories.add(categoryUid);
                    }
                }
            }
        }
    }

    @SuppressWarnings("unchecked")
    private static void collectUnindexed(RecipeRegistry registry) {
        indexing = true;
        try {
            for (IRecipeCategory category : registry.getRecipeCategories()) {
                if (category == null) {
                    continue;
                }
                String categoryUid = category.getUid();
                List<IRecipeWrapper> wrappers = registry.getRecipeWrappers(category);
                if (wrappers == null) {
                    continue;
                }
                for (IRecipeWrapper wrapper : wrappers) {
                    if (wrapper == null) {
                        continue;
                    }
                    if (!ALL_WRAPPERS.contains(wrapper)) {
                        ALL_WRAPPERS.add(wrapper);
                        ZERO_UID_WRAPPERS.add(wrapper);
                    }
                    if (categoryUid != null) {
                        Set<String> categories = WRAPPER_CATEGORIES.get(wrapper);
                        if (categories == null) {
                            categories = new HashSet<>();
                            WRAPPER_CATEGORIES.put(wrapper, categories);
                        }
                        categories.add(categoryUid);
                    }
                }
            }
        } finally {
            indexing = false;
        }
    }

    private static void clearIndex() {
        UID_TO_WRAPPERS.clear();
        WRAPPER_CATEGORIES.clear();
        ALL_WRAPPERS.clear();
        ZERO_UID_WRAPPERS.clear();
    }
}
