package com.ylkkx.jeiknowledge.mixin;

import org.objectweb.asm.tree.ClassNode;
import org.spongepowered.asm.mixin.extensibility.IMixinConfigPlugin;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * 让同一个 jar 同时兼容 Had Enough Items (HEI) 与原版 JEI 4.24.0.1043。
 *
 * 判据：原版 JEI 没有 mezz.jei.search 包（IElementSearch / ElementSearch 等均为 HEI 独有），
 * 因此只要类路径上存在 mezz/jei/search/IElementSearch.class 就是 HEI 环境。
 *
 * 用 getResource 而不是 Class.forName，避免在 mixin 决策阶段触发类加载 / 二次 transform。
 */
public class JeiCompatMixinPlugin implements IMixinConfigPlugin {

	private static final String HEI_MARKER = "mezz/jei/search/IElementSearch.class";

	private static final boolean HEI = jeiknowledge$hasResource(HEI_MARKER);

	private static final Set<String> HEI_ONLY = new HashSet<String>();

	static {
		HEI_ONLY.add("ElementVisibilityHeiMixin");
		HEI_ONLY.add("IngredientBlacklistRuntimeMixin");
	}

	private static boolean jeiknowledge$isHeiOnly(String mixinClassName) {
		String simpleName = mixinClassName.substring(mixinClassName.lastIndexOf('.') + 1);
		return HEI_ONLY.contains(simpleName);
	}

	private static boolean jeiknowledge$hasResource(String path) {
		ClassLoader loader = JeiCompatMixinPlugin.class.getClassLoader();
		if (loader == null) {
			loader = Thread.currentThread().getContextClassLoader();
		}
		return loader != null && loader.getResource(path) != null;
	}

	/** 供调试/自检使用，判断当前是否 HEI 环境。 */
	public static boolean isHeiEnvironment() {
		return HEI;
	}

	@Override
	public void onLoad(String mixinPackage) {
	}

	@Override
	public String getRefMapperConfig() {
		return null;
	}

	@Override
	public boolean shouldApplyMixin(String targetClassName, String mixinClassName) {
		// HEI 环境：全部应用；原版 JEI：跳过两个只针对 HEI 独有方法的 mixin
		return HEI || !jeiknowledge$isHeiOnly(mixinClassName);
	}

	@Override
	public void acceptTargets(Set<String> myTargets, Set<String> otherTargets) {
	}

	@Override
	public List<String> getMixins() {
		return null;
	}

	@Override
	public void preApply(String targetClassName, ClassNode targetClass, String mixinClassName, IMixinInfo mixinInfo) {
	}

	@Override
	public void postApply(String targetClassName, ClassNode targetClass, String mixinClassName, IMixinInfo mixinInfo) {
	}
}
