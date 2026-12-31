package com.ylkkx.jeiknowledge.mixin;

import mezz.jei.gui.recipes.RecipeGuiLogic;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.ArrayList;
import java.util.List;

@Mixin(value = RecipeGuiLogic.class, remap = false)
public class RecipeGuiLogicMixin {

    @SuppressWarnings("rawtypes")
    @Inject(
            method = "getRecipeLayouts(III)Ljava/util/List;",
            at = @At("RETURN"),
            cancellable = true,
            remap = false
    )
    private void jeiknowledge$stripNullLayouts(int recipesPerPage,
                                               int recipeIndexOffset,
                                               int recipeCategoryIndex,
                                               CallbackInfoReturnable<List> cir) {
        List layouts = cir.getReturnValue();
        if (layouts == null || layouts.isEmpty()) {
            return;
        }
        boolean hasNull = false;
        for (Object layout : layouts) {
            if (layout == null) {
                hasNull = true;
                break;
            }
        }
        if (!hasNull) {
            return;
        }
        List<Object> sanitized = new ArrayList<Object>(layouts.size());
        for (Object layout : layouts) {
            if (layout != null) {
                sanitized.add(layout);
            }
        }
        cir.setReturnValue(sanitized);
    }
}
