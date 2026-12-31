package com.ylkkx.jeiknowledge.mixin;

import com.google.common.collect.ImmutableList;

import mezz.jei.api.recipe.IRecipeCategory;
import mezz.jei.api.recipe.IRecipeWrapper;
import mezz.jei.collect.ListMultiMap;
import mezz.jei.recipes.RecipeMap;
import mezz.jei.recipes.RecipeRegistry;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(value = RecipeRegistry.class, remap = false)
public interface RecipeRegistryAccessor {

    @Accessor(value = "recipeInputMap", remap = false)
    RecipeMap jeiknowledge$getInputMap();

    @Accessor(value = "recipeOutputMap", remap = false)
    RecipeMap jeiknowledge$getOutputMap();

    @Accessor(value = "recipeCategories", remap = false)
    ImmutableList<IRecipeCategory> jeiknowledge$getAllRecipeCategories();

    @Accessor(value = "recipeWrappersForCategories", remap = false)
    ListMultiMap<IRecipeCategory, IRecipeWrapper> jeiknowledge$getRecipeWrappersForCategories();
}
