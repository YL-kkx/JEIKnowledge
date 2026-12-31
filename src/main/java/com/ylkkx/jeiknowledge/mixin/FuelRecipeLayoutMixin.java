package com.ylkkx.jeiknowledge.mixin;

import com.ylkkx.jeiknowledge.client.KnowledgeClient;

import mezz.jei.api.gui.IGuiIngredientGroup;
import mezz.jei.api.ingredients.VanillaTypes;
import mezz.jei.api.recipe.IFocus;
import mezz.jei.api.recipe.IRecipeCategory;
import mezz.jei.api.recipe.IRecipeWrapper;
import mezz.jei.gui.recipes.RecipeLayout;

import net.minecraft.item.ItemStack;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import org.spongepowered.asm.mixin.injection.Inject;

@Mixin(value = RecipeLayout.class, remap = false)
public class FuelRecipeLayoutMixin {

    @Inject(
            method = "create(ILmezz/jei/api/recipe/IRecipeCategory;Lmezz/jei/api/recipe/IRecipeWrapper;"
                    + "Lmezz/jei/api/recipe/IFocus;II)Lmezz/jei/gui/recipes/RecipeLayout;",
            at = @At("RETURN"),
            remap = false
    )
    private static void jeiknowledge$pruneLockedFuelCandidates(int ingredientCycleOffset,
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

        IGuiIngredientGroup<ItemStack> itemStacks = layout.getIngredientsGroup(VanillaTypes.ITEM);
        KnowledgeClient.pruneLockedCandidates(itemStacks);
    }
}
