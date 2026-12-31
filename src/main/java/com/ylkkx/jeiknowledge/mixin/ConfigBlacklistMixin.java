package com.ylkkx.jeiknowledge.mixin;

import com.ylkkx.jeiknowledge.client.ElementVisibilityCache;

import mezz.jei.api.ingredients.IIngredientHelper;
import mezz.jei.api.ingredients.IIngredientRegistry;
import mezz.jei.config.Config;
import mezz.jei.config.IngredientBlacklistType;
import mezz.jei.ingredients.IngredientFilter;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = Config.class, remap = false)
public class ConfigBlacklistMixin {

	@Inject(
		method = "addIngredientToConfigBlacklist" + "(Lmezz/jei/ingredients/IngredientFilter;"
				+ "Lmezz/jei/api/ingredients/IIngredientRegistry;Ljava/lang/Object;"
				+ "Lmezz/jei/config/IngredientBlacklistType;Lmezz/jei/api/ingredients/IIngredientHelper;)V",
		at = @At("HEAD"),
		remap = false
	)
	private static void jeiknowledge$onConfigBlacklistAdd(IngredientFilter filter,
			IIngredientRegistry registry, Object ingredient, IngredientBlacklistType blacklistType,
			IIngredientHelper helper, CallbackInfo ci) {
		ElementVisibilityCache.bumpBaseEpoch();
	}

	@Inject(
		method = "removeIngredientFromConfigBlacklist" + "(Lmezz/jei/ingredients/IngredientFilter;"
				+ "Lmezz/jei/api/ingredients/IIngredientRegistry;Ljava/lang/Object;"
				+ "Lmezz/jei/config/IngredientBlacklistType;Lmezz/jei/api/ingredients/IIngredientHelper;)V",
		at = @At("HEAD"),
		remap = false
	)
	private static void jeiknowledge$onConfigBlacklistRemove(IngredientFilter filter,
			IIngredientRegistry registry, Object ingredient, IngredientBlacklistType blacklistType,
			IIngredientHelper helper, CallbackInfo ci) {
		ElementVisibilityCache.bumpBaseEpoch();
	}
}
