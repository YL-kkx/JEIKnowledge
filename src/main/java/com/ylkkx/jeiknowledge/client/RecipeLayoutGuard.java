package com.ylkkx.jeiknowledge.client;

import com.ylkkx.jeiknowledge.JeiAdvancement;

import mezz.jei.api.gui.IRecipeLayout;
import mezz.jei.api.ingredients.IIngredients;
import mezz.jei.api.recipe.IRecipeCategory;
import mezz.jei.api.recipe.IRecipeWrapper;
import mezz.jei.gui.recipes.RecipeLayout;

import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

import java.util.Collections;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;

@SideOnly(Side.CLIENT)
public final class RecipeLayoutGuard {

    private static final Map<RecipeLayout, String> BROKEN_LAYOUTS =
            Collections.synchronizedMap(new WeakHashMap<RecipeLayout, String>());

    private static final Set<String> REPORTED =
            Collections.synchronizedSet(new HashSet<String>());

    private static final int REPORTED_LIMIT = 256;

    private static final boolean DEBUG_GATE = Boolean.getBoolean("jeiknowledge.debug.gate");

    private static final String UNKNOWN_UID = "";

    private RecipeLayoutGuard() {
    }

    @SuppressWarnings({"rawtypes", "unchecked"})
    public static void setRecipeSafely(IRecipeCategory<?> category,
                                       IRecipeLayout layout,
                                       IRecipeWrapper wrapper,
                                       IIngredients ingredients) {
        if (category == null) {
            return;
        }
        try {

            ((IRecipeCategory) category).setRecipe(layout, wrapper, ingredients);
        } catch (RuntimeException | LinkageError t) {
            String categoryUid = uidOf(category);
            if (layout instanceof RecipeLayout) {
                BROKEN_LAYOUTS.put((RecipeLayout) layout, categoryUid);
            }
            report(categoryUid, wrapper, t);
        }
    }

    public static boolean consumeIfBroken(RecipeLayout layout) {
        if (layout == null) {
            return false;
        }
        String categoryUid = BROKEN_LAYOUTS.remove(layout);
        if (categoryUid == null) {
            return false;
        }
        if (!UNKNOWN_UID.equals(categoryUid)) {
            KnowledgeClient.invalidateCategoryVisibility(categoryUid);
        }
        return true;
    }

    private static void report(String categoryUid, IRecipeWrapper wrapper, Throwable failure) {
        String wrapperType = wrapper == null ? "null" : wrapper.getClass().getName();
        String key = categoryUid + '#' + wrapperType + '#' + failure.getClass().getName();
        boolean first;
        synchronized (REPORTED) {
            if (REPORTED.size() >= REPORTED_LIMIT) {
                REPORTED.clear();
            }
            first = REPORTED.add(key);
        }
        if (!first) {
            return;
        }
        JeiAdvancement.LOGGER.warn(
                "[JEI Advancement][JEI-COMPAT] Recipe category {} threw {} while building a layout for {}; "
                        + "the recipe is skipped instead of failing.",
                categoryUid.isEmpty() ? "<unknown>" : categoryUid,
                failure.getClass().getSimpleName(),
                wrapperType);
        if (DEBUG_GATE) {
            JeiAdvancement.LOGGER.warn("[JEI Advancement][JEI-COMPAT] layout failure detail", failure);
        }
    }

    private static String uidOf(IRecipeCategory<?> category) {
        try {
            String uid = category.getUid();
            return uid == null ? UNKNOWN_UID : uid;
        } catch (Throwable t) {
            return UNKNOWN_UID;
        }
    }
}
