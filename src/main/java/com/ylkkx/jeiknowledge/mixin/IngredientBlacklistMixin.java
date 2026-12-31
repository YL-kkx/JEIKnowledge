package com.ylkkx.jeiknowledge.mixin;

import com.ylkkx.jeiknowledge.client.ElementVisibilityCache;

import mezz.jei.api.ingredients.IIngredientHelper;
import mezz.jei.config.IngredientBlacklistType;
import mezz.jei.ingredients.IngredientBlacklistInternal;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = IngredientBlacklistInternal.class, remap = false)
public class IngredientBlacklistMixin {

	@Inject(
		method = "addIngredientToBlacklist(Ljava/lang/Object;Lmezz/jei/api/ingredients/IIngredientHelper;)V",
		at = @At("HEAD"),
		remap = false
	)
	private void jeiknowledge$onApiBlacklistAdd(Object ingredient, IIngredientHelper helper, CallbackInfo ci) {
		ElementVisibilityCache.bumpBaseEpoch();
	}

	@Inject(
		method = "removeIngredientFromBlacklist(Ljava/lang/Object;Lmezz/jei/api/ingredients/IIngredientHelper;)V",
		at = @At("HEAD"),
		remap = false
	)
	private void jeiknowledge$onApiBlacklistRemove(Object ingredient, IIngredientHelper helper, CallbackInfo ci) {
		ElementVisibilityCache.bumpBaseEpoch();
	}

	// 运行时黑名单（add/removeIngredientToRuntimeBlacklist）是 HEI 独有能力，
	// 相关注入已移至 IngredientBlacklistRuntimeMixin（由 mixin 插件按环境剔除）。
}
