package com.ylkkx.jeiknowledge.mixin;

import com.ylkkx.jeiknowledge.client.ElementVisibilityCache;

import mezz.jei.api.ingredients.IIngredientRegistry;
import mezz.jei.ingredients.IngredientBlacklistInternal;
import mezz.jei.ingredients.IngredientFilter;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 仅 Had Enough Items (HEI) 环境生效。
 * 原版 JEI 4.24 的 IngredientFilter 没有 rebindElements / replaceBlacklist 这两个方法，
 * 若本类被应用会直接导致 InvalidInjectionException，故由 JeiCompatMixinPlugin 在
 * 原版 JEI 环境下跳过（shouldApplyMixin 返回 false）。
 */
@Mixin(value = IngredientFilter.class, remap = false)
public class ElementVisibilityHeiMixin {

	@Inject(
		method = "rebindElements(Lmezz/jei/api/ingredients/IIngredientRegistry;)V",
		at = @At("HEAD"),
		remap = false
	)
	private void jeiknowledge$onRebind(IIngredientRegistry registry, CallbackInfo ci) {
		ElementVisibilityCache.invalidateAll();
	}

	@Inject(
		method = "replaceBlacklist(Lmezz/jei/ingredients/IngredientBlacklistInternal;)V",
		at = @At("HEAD"),
		remap = false
	)
	private void jeiknowledge$onReplaceBlacklist(IngredientBlacklistInternal blacklist, CallbackInfo ci) {
		ElementVisibilityCache.invalidateAll();
	}
}
