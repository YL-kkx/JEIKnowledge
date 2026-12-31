package com.ylkkx.jeiknowledge.gate;

import com.ylkkx.jeiknowledge.config.JeiConfig;
import com.ylkkx.jeiknowledge.knowledge.KnowledgeEntry;
import com.ylkkx.jeiknowledge.knowledge.KnowledgeRegistry;
import com.ylkkx.jeiknowledge.uid.UidResolver;

import net.minecraft.item.ItemStack;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;

public final class RecipeGate {

    private static final Set<String> UNLOCKED = new HashSet<>();

    private static volatile Set<String> UNLOCKED_SNAPSHOT = Collections.emptySet();

    private static volatile Set<String> UNLOCKED_VARIANT_PREFIXES = Collections.emptySet();

    private static final AtomicInteger VERSION = new AtomicInteger(0);

    private static volatile boolean BYPASS_ALL;

    private RecipeGate() {
    }

    public static boolean isBypassAll() {
        return BYPASS_ALL;
    }

    public static void setBypassAll(boolean bypass) {
        if (BYPASS_ALL == bypass) {
            return;
        }
        BYPASS_ALL = bypass;
        VERSION.incrementAndGet();
    }

    public static Set<String> unlock(Collection<String> uids) {
        Set<String> added = new HashSet<>();
        if (BYPASS_ALL) {

            return added;
        }
        if (uids == null || uids.isEmpty()) {
            return added;
        }
        Set<String> expanded = KnowledgeRegistry.expandAliases(uids);
        synchronized (UNLOCKED) {
            for (String uid : expanded) {
                if (UNLOCKED.add(uid)) {
                    added.add(uid);
                }
            }
            if (!added.isEmpty()) {
                rebuildSnapshot();
                VERSION.incrementAndGet();
            }
        }
        return added;
    }

    public static boolean replaceAll(Collection<String> uids) {
        if (BYPASS_ALL) {

            return false;
        }
        Set<String> next = new LinkedHashSet<>();
        if (uids != null) {
            next.addAll(KnowledgeRegistry.expandAliases(uids));
        }
        synchronized (UNLOCKED) {
            if (UNLOCKED.equals(next)) {

                return false;
            }
            UNLOCKED.clear();
            UNLOCKED.addAll(next);
            rebuildSnapshot();
        }
        VERSION.incrementAndGet();
        return true;
    }

    public static boolean isUnlocked(String uid) {
        if (BYPASS_ALL) {

            return true;
        }
        return uid != null && UNLOCKED_SNAPSHOT.contains(uid);
    }

    public static boolean isUnlockedAny(Collection<String> uids) {
        if (BYPASS_ALL) {
            return true;
        }
        if (uids == null || uids.isEmpty()) {
            return false;
        }
        Set<String> snapshot = UNLOCKED_SNAPSHOT;
        for (String uid : uids) {
            if (uid != null && snapshot.contains(uid)) {
                return true;
            }
        }
        return false;
    }

    public static boolean isUnlockedAll(Collection<String> uids) {
        if (BYPASS_ALL) {
            return true;
        }
        if (uids == null || uids.isEmpty()) {
            return true;
        }
        Set<String> snapshot = UNLOCKED_SNAPSHOT;
        for (String uid : uids) {
            if (uid == null || !snapshot.contains(uid)) {
                return false;
            }
        }
        return true;
    }

    public static boolean isUnlockedVariant(String baseUid) {
        if (BYPASS_ALL) {
            return true;
        }
        if (baseUid == null || baseUid.isEmpty()) {
            return false;
        }

        return UNLOCKED_VARIANT_PREFIXES.contains(baseUid);
    }

    public static boolean isFluidContainerUnlocked(String itemUid) {
        return itemUid != null && !itemUid.isEmpty() && isUnlocked(itemUid);
    }

    @Deprecated
    public static boolean isFluidContainerUnlocked(String itemUid, String fluidUid) {
        return isFluidContainerUnlocked(itemUid);
    }

    public static Set<String> getUnlockedUids() {
        return Collections.unmodifiableSet(new HashSet<>(UNLOCKED_SNAPSHOT));
    }

    public static int version() {
        return VERSION.get();
    }

    public static void bumpVersion() {
        VERSION.incrementAndGet();
    }

    public static boolean reset() {
        boolean changed;
        synchronized (UNLOCKED) {
            changed = !UNLOCKED.isEmpty();
            if (changed) {
                UNLOCKED.clear();
                rebuildSnapshot();
            }
        }
        if (changed) {
            VERSION.incrementAndGet();
        }
        return changed;
    }

    private static void rebuildSnapshot() {
        Set<String> snapshot = new HashSet<>(UNLOCKED);
        UNLOCKED_SNAPSHOT = Collections.unmodifiableSet(snapshot);
        UNLOCKED_VARIANT_PREFIXES = Collections.unmodifiableSet(buildVariantPrefixes(snapshot));
    }

    private static Set<String> buildVariantPrefixes(Set<String> uids) {
        Set<String> prefixes = new HashSet<>();
        for (String uid : uids) {
            if (uid == null || uid.isEmpty()) {
                continue;
            }
            int colon = uid.indexOf(':');
            while (colon > 0) {
                prefixes.add(uid.substring(0, colon));
                colon = uid.indexOf(':', colon + 1);
            }
        }
        return prefixes;
    }

    public static Set<String> unlockedSnapshotView() {
        return UNLOCKED_SNAPSHOT;
    }

    public static <T> boolean areAllInputSlotsSatisfied(
            Collection<? extends Collection<T>> inputSlots,
            java.util.function.Predicate<? super T> candidateSatisfied) {
        if (inputSlots == null) {
            return false;
        }
        boolean hasInput = false;
        for (Collection<T> slot : inputSlots) {
            if (slot == null || slot.isEmpty()) {
                continue;
            }
            boolean sawCandidate = false;
            boolean satisfied = false;
            for (T candidate : slot) {
                if (candidate == null) {
                    continue;
                }
                sawCandidate = true;
                if (candidateSatisfied.test(candidate)) {
                    satisfied = true;
                    break;
                }
            }
            if (!sawCandidate) {
                continue;
            }
            hasInput = true;
            if (!satisfied) {
                return false;
            }
        }
        return hasInput;
    }

    public static boolean isRecipeVisibleBySlots(Collection<? extends Collection<String>> inputSlots,
                                                 Collection<String> recipeOutputs) {
        boolean hasInputSlot = false;
        if (inputSlots != null) {
            for (Collection<String> slot : inputSlots) {
                if (slot == null || slot.isEmpty()) {

                    continue;
                }
                hasInputSlot = true;
                if (isUnlockedAny(slot)) {

                    return true;
                }
            }
        }
        if (hasInputSlot) {

            return false;
        }
        if (recipeOutputs == null || recipeOutputs.isEmpty()) {
            return !JeiConfig.isHideZeroIngredientRecipes();
        }
        return isUnlockedAny(recipeOutputs);
    }

    public static boolean isRecipeVisible(Set<String> recipeInputs, Set<String> recipeOutputs) {
        boolean hasInput = recipeInputs != null && !recipeInputs.isEmpty();
        if (hasInput) {
            return isUnlockedAny(recipeInputs);
        }
        boolean hasOutput = recipeOutputs != null && !recipeOutputs.isEmpty();
        if (hasOutput) {
            return isUnlockedAny(recipeOutputs);
        }

        return !JeiConfig.isHideZeroIngredientRecipes();
    }

    public static boolean isRecipeVisible(List<?> inputStacks, List<?> outputStacks) {
        return isRecipeVisibleBySlots(extractSlots(inputStacks), extractUids(outputStacks));
    }

    public static Set<String> filterItemUids(Collection<String> uids) {
        Set<String> result = new LinkedHashSet<>();
        if (uids == null) {
            return result;
        }
        for (String uid : uids) {
            if (uid == null || uid.isEmpty()) {
                continue;
            }

            if (UidResolver.isAuxiliaryUid(uid)) {
                continue;
            }
            result.add(uid);
        }
        return result;
    }

    public static Set<String> itemSlotUids(ItemStack stack) {
        Set<String> uids = new LinkedHashSet<>();
        if (stack == null || stack.isEmpty()) {
            return uids;
        }
        uids.addAll(filterItemUids(UidResolver.focusUids(stack)));
        if (stack.getMetadata() == UidResolver.WILDCARD_META) {
            String base = UidResolver.itemWildcardUid(stack);
            if (base != null && !base.isEmpty()) {
                Set<String> snapshot = UNLOCKED_SNAPSHOT;
                for (String uid : snapshot) {
                    if (uid.length() > base.length()
                            && uid.startsWith(base)
                            && uid.charAt(base.length()) == ':') {
                        uids.add(uid);
                    }
                }
            }
        }
        return uids;
    }

    public static boolean isKnowledgeUnlocked(KnowledgeEntry entry) {
        return entry != null && isUnlocked(entry.getUid());
    }

    private static List<Set<String>> extractSlots(List<?> stacks) {
        List<Set<String>> slots = new ArrayList<>();
        if (stacks == null || stacks.isEmpty()) {
            return slots;
        }
        for (Object obj : stacks) {
            Set<String> candidates = new LinkedHashSet<>();
            if (obj instanceof ItemStack) {
                candidates.addAll(itemSlotUids((ItemStack) obj));
            } else if (obj instanceof Collection) {
                for (Object inner : (Collection<?>) obj) {
                    if (inner instanceof ItemStack) {
                        candidates.addAll(itemSlotUids((ItemStack) inner));
                    }
                }
            }
            slots.add(candidates);
        }
        return slots;
    }

    private static Set<String> extractUids(List<?> stacks) {
        Set<String> uids = new LinkedHashSet<>();
        if (stacks == null || stacks.isEmpty()) {
            return uids;
        }
        for (Object obj : stacks) {
            if (obj instanceof ItemStack) {
                uids.addAll(itemSlotUids((ItemStack) obj));
            } else if (obj instanceof Collection) {
                for (Object inner : (Collection<?>) obj) {
                    if (inner instanceof ItemStack) {
                        uids.addAll(itemSlotUids((ItemStack) inner));
                    }
                }
            }
        }
        return uids;
    }
}
