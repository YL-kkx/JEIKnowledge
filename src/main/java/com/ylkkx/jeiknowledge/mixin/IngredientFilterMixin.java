package com.ylkkx.jeiknowledge.mixin;

import com.ylkkx.jeiknowledge.client.KnowledgeClient;
import com.ylkkx.jeiknowledge.gate.RecipeGate;

import mezz.jei.ingredients.IngredientFilter;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.List;

@Mixin(value = IngredientFilter.class, remap = false)
public class IngredientFilterMixin {

    @Shadow
    private String filterCached;

    private int jeiknowledge$lastVersion = -1;

    @Inject(method = "getIngredientList()Ljava/util/List;", at = @At("HEAD"), remap = false)
    private void jeiknowledge$invalidateOnKnowledgeChange(CallbackInfoReturnable<List> cir) {
        int version = RecipeGate.version();
        if (version != jeiknowledge$lastVersion) {
            jeiknowledge$lastVersion = version;
            this.filterCached = null;
        }
    }

    @Inject(method = "getIngredientList(Ljava/lang/String;)Ljava/util/List;",
            at = @At("HEAD"), remap = false)
    private void jeiknowledge$invalidateOnKnowledgeChangeForText(String filterText,
                                                                CallbackInfoReturnable<List> cir) {
        int version = RecipeGate.version();
        if (version != jeiknowledge$lastVersion) {
            jeiknowledge$lastVersion = version;
            this.filterCached = null;
        }
    }

    @Inject(method = "getIngredientList()Ljava/util/List;", at = @At("RETURN"), cancellable = true, remap = false)
    private void jeiknowledge$filterListOutput(CallbackInfoReturnable<List> cir) {
        List original = cir.getReturnValue();
        List filtered = KnowledgeClient.filterIngredients(original);
        if (filtered != original) {
            cir.setReturnValue(filtered);
        }
    }

    @Inject(method = "getIngredientListUncached(Ljava/lang/String;)Ljava/util/List;",
            at = @At("RETURN"), cancellable = true, remap = false)
    private void jeiknowledge$filterElements(String filterText, CallbackInfoReturnable<List> cir) {
        List original = cir.getReturnValue();
        List filtered = KnowledgeClient.filterIngredients(original);
        if (filtered != original) {
            cir.setReturnValue(filtered);
        }
    }
}
