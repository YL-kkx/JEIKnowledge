package com.ylkkx.jeiknowledge.mixin;

import com.ylkkx.jeiknowledge.client.ElementVisibilityCache;

import mezz.jei.config.EditModeToggleEvent;
import mezz.jei.gui.ingredients.IIngredientListElement;
import mezz.jei.ingredients.IngredientFilter;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = IngredientFilter.class, remap = false)
public class ElementVisibilityMixin {

	@Inject(method = "updateHidden()V", at = @At("HEAD"), cancellable = true, remap = false)
	private void jeiknowledge$fastUpdateHidden(CallbackInfo ci) {
		if (ElementVisibilityCache.updateAll((IngredientFilter) (Object) this)) {
			ci.cancel();
		}
	}

	@Inject(
		method = "updateHiddenState(Lmezz/jei/gui/ingredients/IIngredientListElement;)V",
		at = @At("HEAD"),
		cancellable = true,
		remap = false
	)
	private void jeiknowledge$cachedHiddenState(IIngredientListElement<?> element, CallbackInfo ci) {
		if (ElementVisibilityCache.apply(element, (IngredientFilter) (Object) this)) {
			ci.cancel();
		}
	}

	// rebindElements / replaceBlacklist 是 HEI 独有方法，已移至 ElementVisibilityHeiMixin
	// （由 JeiCompatMixinPlugin 在原版 JEI 环境下跳过该 mixin）。
	@Inject(
		method = "onEditModeToggleEvent(Lmezz/jei/config/EditModeToggleEvent;)V",
		at = @At("HEAD"),
		remap = false
	)
	private void jeiknowledge$onEditModeToggle(EditModeToggleEvent event, CallbackInfo ci) {
		ElementVisibilityCache.bumpBaseEpoch();
	}
}
