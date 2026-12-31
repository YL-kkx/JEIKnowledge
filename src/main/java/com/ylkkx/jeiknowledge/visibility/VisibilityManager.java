package com.ylkkx.jeiknowledge.visibility;

import com.ylkkx.jeiknowledge.gate.RecipeGate;
import com.ylkkx.jeiknowledge.knowledge.KnowledgeEntry;

import net.minecraft.item.ItemStack;

import java.util.Collection;
import java.util.List;
import java.util.Set;

public final class VisibilityManager {

    private VisibilityManager() {
    }

    public static boolean isAllVisible() {
        return RecipeGate.isBypassAll();
    }

    public static boolean isRecipeVisible(Set<String> recipeInputs, Set<String> recipeOutputs) {
        if (isAllVisible()) {
            return true;
        }
        return RecipeGate.isRecipeVisible(recipeInputs, recipeOutputs);
    }

    public static boolean isRecipeVisibleBySlots(Collection<? extends Collection<String>> inputSlots,
                                                 Collection<String> outputUids) {
        if (isAllVisible()) {
            return true;
        }
        return RecipeGate.isRecipeVisibleBySlots(inputSlots, outputUids);
    }

    public static boolean isRecipeVisible(List<?> inputStacks, List<?> outputStacks) {
        if (isAllVisible()) {
            return true;
        }
        return RecipeGate.isRecipeVisible(inputStacks, outputStacks);
    }

    public static boolean isRecipeCategoryVisible(boolean[] recipeVisibleFlags) {
        if (isAllVisible()) {
            return true;
        }
        if (recipeVisibleFlags == null) {
            return false;
        }
        for (boolean visible : recipeVisibleFlags) {
            if (visible) {
                return true;
            }
        }
        return false;
    }

    public static boolean isRecipeCategoryVisible(Collection<?> visibleRecipes) {
        if (isAllVisible()) {
            return true;
        }
        return visibleRecipes != null && !visibleRecipes.isEmpty();
    }

    public static boolean isItemVisible(String itemUid) {
        if (isAllVisible()) {
            return true;
        }
        return itemUid != null && RecipeGate.isUnlocked(itemUid);
    }

    public static boolean isItemVisible(ItemStack stack) {
        if (isAllVisible()) {
            return stack != null && !stack.isEmpty();
        }
        if (stack == null || stack.isEmpty()) {
            return false;
        }
        return RecipeGate.isUnlockedAny(RecipeGate.itemSlotUids(stack));
    }

    public static boolean isItemVisible(KnowledgeEntry entry) {
        if (isAllVisible()) {
            return entry != null;
        }
        return entry != null && RecipeGate.isUnlockedAny(entry.getFoci());
    }

    public static void invalidateCategoryCache() {

    }

    public static void reset() {
        invalidateCategoryCache();
    }
}
