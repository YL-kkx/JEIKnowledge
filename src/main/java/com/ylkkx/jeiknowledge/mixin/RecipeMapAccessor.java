package com.ylkkx.jeiknowledge.mixin;

import mezz.jei.api.recipe.IRecipeCategory;
import mezz.jei.api.recipe.IRecipeWrapper;
import mezz.jei.collect.Table;
import mezz.jei.recipes.RecipeMap;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import java.util.List;

@Mixin(value = RecipeMap.class, remap = false)
public interface RecipeMapAccessor {

    @Accessor(value = "recipeWrapperTable", remap = false)
    Table<IRecipeCategory, String, List<IRecipeWrapper>> jeiknowledge$getWrapperTable();
}
