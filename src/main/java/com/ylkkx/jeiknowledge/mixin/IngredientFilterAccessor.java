package com.ylkkx.jeiknowledge.mixin;

import mezz.jei.ingredients.IngredientBlacklistInternal;
import mezz.jei.ingredients.IngredientFilter;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(value = IngredientFilter.class, remap = false)
public interface IngredientFilterAccessor {

	/**
	 * HEI 与原版 JEI 4.24 都有该字段（HEI 非 final、原版 final，getter 只读不受影响）。
	 */
	@Accessor("blacklist")
	IngredientBlacklistInternal heik$blacklist();
}
