package com.ylkkx.jeiknowledge.mixin;

import com.ylkkx.jeiknowledge.client.KnowledgeClient;
import com.ylkkx.jeiknowledge.client.RecipeHideSync;
import com.ylkkx.jeiknowledge.gate.RecipeGate;

import mezz.jei.api.recipe.IFocus;
import mezz.jei.api.recipe.IRecipeCategory;
import mezz.jei.api.recipe.IRecipeWrapper;
import mezz.jei.recipes.RecipeRegistry;

import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.Collections;
import java.util.List;
import java.util.Set;

@Mixin(value = RecipeRegistry.class, remap = false)
public class RecipeRegistryMixin {

    @Shadow
    @Final
    private List<IRecipeCategory> recipeCategoriesVisibleCache;

    @Shadow
    @Final
    private Set<String> hiddenRecipeCategoryUids;

    @Unique
    private int jeiknowledge$categoryVersion = Integer.MIN_VALUE;

    @Inject(method = "isCategoryVisible(Lmezz/jei/api/recipe/IRecipeCategory;)Z",
            at = @At("HEAD"), cancellable = true)
    private void jeiknowledge$gateCategoryVisible(IRecipeCategory category,
                                                  CallbackInfoReturnable<Boolean> cir) {
        if (RecipeHideSync.isIndexing()) {

            cir.setReturnValue(true);
            return;
        }
        if (category == null || category.getUid() == null) {
            return;
        }
        if (hiddenRecipeCategoryUids != null && hiddenRecipeCategoryUids.contains(category.getUid())) {
            return;
        }
        cir.setReturnValue(KnowledgeClient.isCategoryVisible(category.getUid()));
    }

    @Inject(method = "getRecipeCategories()Ljava/util/List;", at = @At("HEAD"))
    private void jeiknowledge$invalidateCategoryCache(CallbackInfoReturnable<List> cir) {

        if (KnowledgeClient.isRecipesGuiOpen()) {
            return;
        }
        int version = RecipeGate.version();
        if (version != jeiknowledge$categoryVersion) {
            jeiknowledge$categoryVersion = version;
            this.recipeCategoriesVisibleCache.clear();
        }
    }

    @Inject(method = "getRecipeCategories()Ljava/util/List;",
            at = @At("RETURN"), cancellable = true)
    private void jeiknowledge$filterCategories(CallbackInfoReturnable<List> cir) {
        if (RecipeHideSync.isIndexing()) {
            return;
        }
        if (KnowledgeClient.isRecipesGuiOpen()) {

            return;
        }
        List original = cir.getReturnValue();
        List filtered = KnowledgeClient.filterCategories(original);
        if (filtered != original) {
            cir.setReturnValue(filtered);
        }
    }

    @Inject(method = "getRecipeCategories(Ljava/util/List;)Ljava/util/List;",
            at = @At("RETURN"), cancellable = true)
    private void jeiknowledge$filterCategoriesByUid(List categoryUids, CallbackInfoReturnable<List> cir) {
        List original = cir.getReturnValue();
        List filtered = KnowledgeClient.filterCategories(original);
        if (filtered != original) {
            cir.setReturnValue(filtered);
        }
    }

    @Inject(method = "getRecipeCategories(Lmezz/jei/api/recipe/IFocus;)Ljava/util/List;",
            at = @At("RETURN"), cancellable = true)
    private void jeiknowledge$filterCategoriesByFocus(IFocus focus, CallbackInfoReturnable<List> cir) {
        if (KnowledgeClient.isFocusIngredientLocked(focus)) {
            cir.setReturnValue(Collections.emptyList());
            return;
        }
        List original = cir.getReturnValue();
        List filtered = KnowledgeClient.filterCategories(original);
        if (filtered != original) {
            cir.setReturnValue(filtered);
        }
    }

    @Inject(
            method = "getRecipeWrappers(Lmezz/jei/api/recipe/IRecipeCategory;)Ljava/util/List;",
            at = @At("RETURN"),
            cancellable = true
    )
    private void jeiknowledge$filterCategoryRecipes(IRecipeCategory category, CallbackInfoReturnable<List> cir) {
        if (RecipeHideSync.isIndexing()) {
            return;
        }
        if (RecipeHideSync.isActive()) {

            List original = cir.getReturnValue();
            List filtered = KnowledgeClient.filterUnindexedRecipes(original);
            if (filtered != original) {
                cir.setReturnValue(filtered);
            }
            return;
        }
        List original = cir.getReturnValue();
        String categoryUid = category == null ? null : category.getUid();
        List filtered = KnowledgeClient.filterRecipesForCategory(categoryUid, original);
        if (filtered != original) {
            cir.setReturnValue(filtered);
        }
    }

    @Inject(method = "addRecipeUnchecked", at = @At("RETURN"))
    private void jeiknowledge$onRecipeAdded(Object ingredient, IRecipeWrapper wrapper,
                                           IRecipeCategory category, CallbackInfo ci) {
        RecipeHideSync.onRecipeAdded(wrapper, category);
    }

    @Inject(method = "getRecipeCatalysts(Lmezz/jei/api/recipe/IRecipeCategory;)Ljava/util/List;",
            at = @At("RETURN"), cancellable = true)
    private void jeiknowledge$filterCatalysts(IRecipeCategory category, CallbackInfoReturnable<List> cir) {
        List original = cir.getReturnValue();
        List filtered = KnowledgeClient.filterCatalysts(original);
        if (filtered != original) {
            cir.setReturnValue(filtered);
        }
    }

    @Inject(
            method = "getRecipeWrappers(Lmezz/jei/api/recipe/IRecipeCategory;Lmezz/jei/api/recipe/IFocus;)Ljava/util/List;",
            at = @At("RETURN"),
            cancellable = true
    )
    private void jeiknowledge$filterFocusRecipes(IRecipeCategory category, IFocus focus,
                                                CallbackInfoReturnable<List> cir) {
        if (KnowledgeClient.isFocusIngredientLocked(focus)) {
            cir.setReturnValue(Collections.emptyList());
            return;
        }

        List original = cir.getReturnValue();
        List filtered = KnowledgeClient.filterRecipes(original);
        if (filtered != original) {
            cir.setReturnValue(filtered);
        }
    }
}
