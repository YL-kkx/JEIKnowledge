package com.ylkkx.jeiknowledge.mixin;

import com.ylkkx.jeiknowledge.client.KnowledgeClient;
import com.ylkkx.jeiknowledge.config.JeiConfig;

import mezz.jei.api.recipe.IRecipeCategory;
import mezz.jei.gui.recipes.IRecipeGuiLogic;
import mezz.jei.gui.recipes.RecipeCategoryTab;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

import java.util.List;

@Mixin(value = RecipeCategoryTab.class, remap = false)
public class RecipeCategoryTabMixin {

    @SuppressWarnings("rawtypes")
    @Redirect(
            method = "draw(Lnet/minecraft/client/Minecraft;ZII)V",
            at = @At(
                    value = "INVOKE",
                    target = "Lmezz/jei/gui/recipes/IRecipeGuiLogic;getRecipeCatalysts(Lmezz/jei/api/recipe/IRecipeCategory;)Ljava/util/List;"
            ),
            remap = false
    )
    private List jeiknowledge$unfilteredTabCatalysts(IRecipeGuiLogic logic, IRecipeCategory category) {
        List filtered = logic.getRecipeCatalysts(category);
        if (filtered != null && !filtered.isEmpty()) {
            return filtered;
        }
        if (!JeiConfig.isGateEnabled()) {
            return filtered;
        }
        List raw = KnowledgeClient.rawCatalysts(category);
        if (raw != null && !raw.isEmpty()) {
            return raw;
        }
        return filtered;
    }
}
