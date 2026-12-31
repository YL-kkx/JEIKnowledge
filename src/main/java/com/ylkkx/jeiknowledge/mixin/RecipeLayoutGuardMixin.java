package com.ylkkx.jeiknowledge.mixin;

import com.ylkkx.jeiknowledge.client.RecipeLayoutGuard;

import mezz.jei.api.gui.IRecipeLayout;
import mezz.jei.api.ingredients.IIngredients;
import mezz.jei.api.recipe.IFocus;
import mezz.jei.api.recipe.IRecipeCategory;
import mezz.jei.api.recipe.IRecipeWrapper;
import mezz.jei.gui.recipes.RecipeLayout;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = RecipeLayout.class, remap = false)
public class RecipeLayoutGuardMixin {

    private static final String CREATE_DESC = "create(ILmezz/jei/api/recipe/IRecipeCategory;"
            + "Lmezz/jei/api/recipe/IRecipeWrapper;Lmezz/jei/api/recipe/IFocus;II)"
            + "Lmezz/jei/gui/recipes/RecipeLayout;";

    @Redirect(
            method = CREATE_DESC,
            at = @At(
                    value = "INVOKE",
                    target = "Lmezz/jei/api/recipe/IRecipeCategory;setRecipe("
                            + "Lmezz/jei/api/gui/IRecipeLayout;"
                            + "Lmezz/jei/api/recipe/IRecipeWrapper;"
                            + "Lmezz/jei/api/ingredients/IIngredients;)V"
            ),
            remap = false
    )
    private static void jeiknowledge$guardSetRecipe(IRecipeCategory<?> category,
                                                    IRecipeLayout recipeLayout,
                                                    IRecipeWrapper recipeWrapper,
                                                    IIngredients ingredients) {
        RecipeLayoutGuard.setRecipeSafely(category, recipeLayout, recipeWrapper, ingredients);
    }

    @Inject(method = CREATE_DESC, at = @At("RETURN"), cancellable = true, remap = false)
    private static void jeiknowledge$dropBrokenLayout(int ingredientCycleOffset,
                                                      IRecipeCategory<?> category,
                                                      IRecipeWrapper recipeWrapper,
                                                      IFocus<?> focus,
                                                      int posX,
                                                      int posY,
                                                      CallbackInfoReturnable<RecipeLayout> cir) {
        RecipeLayout layout = cir.getReturnValue();
        if (layout == null) {

            return;
        }
        if (RecipeLayoutGuard.consumeIfBroken(layout)) {
            cir.setReturnValue(null);
        }
    }
}
