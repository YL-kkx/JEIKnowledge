package com.ylkkx.jeiknowledge.mixin;

import com.ylkkx.jeiknowledge.client.ElementVisibilityCache;

import mezz.jei.api.ingredients.IIngredientHelper;
import mezz.jei.ingredients.IngredientBlacklistInternal;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 仅 Had Enough Items (HEI) 环境生效。
 * 运行时黑名单（runtimeIngredientBlacklist 及两个 mutator）是 HEI 新增能力，
 * 原版 JEI 4.24 的 IngredientBlacklistInternal 只有 4 个方法，无法注入，
 * 故由 JeiCompatMixinPlugin 在原版 JEI 环境下跳过。
 */
@Mixin(value = IngredientBlacklistInternal.class, remap = false)
public class IngredientBlacklistRuntimeMixin {

	@Inject(
		method = "addIngredientToRuntimeBlacklist(Ljava/lang/Object;Lmezz/jei/api/ingredients/IIngredientHelper;)V",
		at = @At("HEAD"),
		remap = false
	)
	private void jeiknowledge$onRuntimeBlacklistAdd(Object ingredient, IIngredientHelper helper, CallbackInfo ci) {
		ElementVisibilityCache.bumpBaseEpoch();
	}

	@Inject(
		method = "removeIngredientFromRuntimeBlacklist(Ljava/lang/Object;Lmezz/jei/api/ingredients/IIngredientHelper;)V",
		at = @At("HEAD"),
		remap = false
	)
	private void jeiknowledge$onRuntimeBlacklistRemove(Object ingredient, IIngredientHelper helper, CallbackInfo ci) {
		ElementVisibilityCache.bumpBaseEpoch();
	}
}
