package com.ylkkx.jeiknowledge.client;

import com.ylkkx.jeiknowledge.JeiAdvancement;
import com.ylkkx.jeiknowledge.mixin.IngredientFilterAccessor;
import com.ylkkx.jeiknowledge.uid.UidResolver;

import mezz.jei.api.ingredients.IIngredientHelper;
import mezz.jei.config.Config;
import mezz.jei.gui.ingredients.IIngredientListElement;
import mezz.jei.ingredients.IngredientBlacklistInternal;
import mezz.jei.ingredients.IngredientFilter;

import net.minecraft.item.ItemStack;
import net.minecraftforge.oredict.OreDictionary;

import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.Set;

public final class ElementVisibilityCache {

	private static final class Meta {
		final Set<String> uids;
		final String wildcardBase;
		final boolean itemStack;

		boolean base;

		int baseEpoch;
		final IIngredientHelper<?> helper;
		boolean raw;

		Meta(Set<String> uids, String wildcardBase, boolean itemStack,
				boolean base, int baseEpoch, IIngredientHelper<?> helper, boolean raw) {
			this.uids = uids;
			this.wildcardBase = wildcardBase;
			this.itemStack = itemStack;
			this.base = base;
			this.baseEpoch = baseEpoch;
			this.helper = helper;
			this.raw = raw;
		}
	}

	private static final IdentityHashMap<IIngredientListElement<?>, Meta> META = new IdentityHashMap<>();

	private static final Map<String, Set<IIngredientListElement<?>>> UID_TO_ELEMENTS =
			new HashMap<>();
	private static IngredientFilter boundFilter;
	private static IIngredientListElement<?>[] snapshot;

	private static Collection<String> pendingTouchedUids;

	private static final java.util.concurrent.atomic.AtomicInteger BASE_EPOCH =
			new java.util.concurrent.atomic.AtomicInteger();

	public static void bumpBaseEpoch() {
		BASE_EPOCH.incrementAndGet();
	}

	private ElementVisibilityCache() {
	}

	public static void invalidateAll() {
		META.clear();
		UID_TO_ELEMENTS.clear();
		snapshot = null;
		boundFilter = null;
		pendingTouchedUids = null;
	}

	// ---------------------------------------------------------------
	// 环境兼容层：HEI 与原版 JEI 4.24 的 IngredientFilter / Blacklist 成员不同，
	// 这里用反射做软失败，保证同一份 class 文件在两套环境都能工作。
	// ---------------------------------------------------------------

	/** HEI: elementSearch（IElementSearch）；原版 JEI: elementList（NonNullList）。 */
	private static final java.lang.reflect.Field FILTER_ALL_FIELD =
			jeiknowledge$findField(IngredientFilter.class, "elementSearch", "elementList");

	private static boolean warnedMissingElementsField;

	/** HEI 独有：IngredientBlacklistInternal#isIngredientBlacklistedByApiOrRuntime。 */
	private static java.lang.reflect.Method RUNTIME_BLACKLIST_QUERY;
	private static boolean runtimeQueryResolved;
	private static boolean warnedRuntimeQuery;

	private static java.lang.reflect.Field jeiknowledge$findField(Class<?> owner, String... names) {
		for (String name : names) {
			try {
				java.lang.reflect.Field field = owner.getDeclaredField(name);
				field.setAccessible(true);
				return field;
			} catch (NoSuchFieldException ignored) {
				// 试下一个候选名
			} catch (Throwable ignored) {
				// setAccessible 被拒等，直接放弃该候选
			}
		}
		return null;
	}

	private static Object jeiknowledge$collectAllElements(IngredientFilter filter) throws Exception {
		java.lang.reflect.Field field = FILTER_ALL_FIELD;
		if (field == null) {
			if (!warnedMissingElementsField) {
				warnedMissingElementsField = true;
				JeiAdvancement.LOGGER.warn(
						"[JEI Advancement] IngredientFilter 上找不到 elementSearch/elementList 字段，"
								+ "本次跳过知识可见性快速路径（回落到 JEI 原生 updateHidden）。");
			}
			return null;
		}
		Object value = field.get(filter);
		if (value == null || value instanceof java.util.Collection) {
			return value;
		}
		java.lang.reflect.Method getAll = value.getClass().getMethod("getAllIngredients");
		return getAll.invoke(value);
	}

	@SuppressWarnings({"unchecked", "rawtypes"})
	private static boolean jeiknowledge$isBlacklisted(IngredientBlacklistInternal blacklist, Object ingredient,
			IIngredientHelper helper) {
		if (!runtimeQueryResolved) {
			runtimeQueryResolved = true;
			try {
				RUNTIME_BLACKLIST_QUERY = IngredientBlacklistInternal.class.getMethod(
						"isIngredientBlacklistedByApiOrRuntime", Object.class, IIngredientHelper.class);
			} catch (NoSuchMethodException absent) {
				// 原版 JEI 没有运行时黑名单语义，降级为 API 黑名单（正常路径，非异常）
				JeiAdvancement.LOGGER.debug(
						"[JEI Advancement] 当前为原版 JEI 环境，黑名单查询降级为 isIngredientBlacklisted。");
			}
		}
		if (RUNTIME_BLACKLIST_QUERY != null) {
			try {
				return (Boolean) RUNTIME_BLACKLIST_QUERY.invoke(blacklist, ingredient, helper);
			} catch (Throwable t) {
				if (!warnedRuntimeQuery) {
					warnedRuntimeQuery = true;
					JeiAdvancement.LOGGER.warn(
							"[JEI Advancement] 运行时黑名单反射查询失败，本次按「已黑名单」保守处理。", t);
				}
				return true;
			}
		}
		return blacklist.isIngredientBlacklisted(ingredient, helper);
	}

	public static void setTouchedUids(Collection<String> touchedUids) {
		pendingTouchedUids = touchedUids == null || touchedUids.isEmpty() ? null : touchedUids;
	}

	public static boolean updateAll(IngredientFilter filter) {
		if (filter == null) {
			return false;
		}
		try {
			if (boundFilter != filter || snapshot == null) {
				if (boundFilter != filter) {

					META.clear();
					UID_TO_ELEMENTS.clear();
				}
				boundFilter = filter;
				// 取「全部元素」快照：HEI 走 elementSearch#getAllIngredients()，原版 JEI 走 elementList。
				// 注意不能用 getFilteredIngredients()：那条链最终按 isVisible() 过滤，
				// 会把已隐藏元素排除在快照外，导致它们永远无法被重新点亮。
				Object all = jeiknowledge$collectAllElements(filter);
				if (!(all instanceof java.util.Collection)) {
					return false;
				}
				snapshot = ((java.util.Collection<?>) all)
						.toArray(new IIngredientListElement[0]);
			}
			boolean bypass = KnowledgeClient.isCreativeBypass();
			Collection<String> touched = pendingTouchedUids;
			pendingTouchedUids = null;
			if (touched != null && META.size() == snapshot.length) {

				boolean changed = false;
				Set<IIngredientListElement<?>> affected =
						Collections.newSetFromMap(new IdentityHashMap<IIngredientListElement<?>, Boolean>());
				for (String uid : touched) {
					collectAffected(uid, affected);
				}
				for (IIngredientListElement<?> element : affected) {
					try {

						changed |= applyInternal(element, filter, bypass, false);
					} catch (Throwable ignored) {

					}
				}
				if (changed) {

					filter.invalidateCache();
				}
				return true;
			}
			boolean changed = false;
			for (IIngredientListElement<?> element : snapshot) {
				try {

					changed |= applyInternal(element, filter, bypass, false);
				} catch (Throwable ignored) {

				}
			}
			if (changed) {
				filter.invalidateCache();
			}
			return true;
		} catch (Throwable t) {

			snapshot = null;
			return false;
		}
	}

	private static void collectAffected(String uid, Set<IIngredientListElement<?>> out) {
		if (uid == null || uid.isEmpty()) {
			return;
		}
		addAffected(uid, out);
		int colon = uid.indexOf(':');
		while (colon > 0) {
			addAffected(uid.substring(0, colon), out);
			colon = uid.indexOf(':', colon + 1);
		}
	}

	private static void addAffected(String key, Set<IIngredientListElement<?>> out) {
		Set<IIngredientListElement<?>> bucket = UID_TO_ELEMENTS.get(key);
		if (bucket != null) {
			out.addAll(bucket);
		}
	}

	public static boolean apply(IIngredientListElement<?> element, IngredientFilter filter) {
		if (element == null || filter == null) {
			return false;
		}
		try {
			if (boundFilter != filter) {
				META.clear();
				UID_TO_ELEMENTS.clear();
				snapshot = null;
				boundFilter = filter;
			}
			if (applyInternal(element, filter, KnowledgeClient.isCreativeBypass(), true)) {

				filter.invalidateCache();
			}
			return true;
		} catch (Throwable t) {
			return false;
		}
	}

	@SuppressWarnings({"unchecked", "rawtypes"})
	private static boolean applyInternal(IIngredientListElement<?> element, IngredientFilter filter,
			boolean bypass, boolean refreshBase) {
		IIngredientHelper helper = element.getIngredientHelper();
		Meta meta = META.get(element);
		if (meta == null || meta.helper != helper) {
			if (meta != null) {
				unregisterIndex(element, meta);
			}
			meta = build(element, helper, filter);
			META.put(element, meta);
			registerIndex(element, meta);
		} else {
			int epoch = BASE_EPOCH.get();
			if (refreshBase || meta.baseEpoch != epoch) {

				meta.base = computeBase(element, helper, filter);
				meta.baseEpoch = epoch;
			}
		}
		boolean knowledge = bypass
				|| KnowledgeClient.isVisibleForListByCachedUids(meta.uids, meta.wildcardBase, meta.itemStack);
		boolean want = meta.base && knowledge;
		if (want != meta.raw) {
			element.setVisible(want);
			meta.raw = want;
			return true;
		}
		return false;
	}

	private static void registerIndex(IIngredientListElement<?> element, Meta meta) {
		for (String uid : meta.uids) {
			indexElement(uid, element);
		}
		if (meta.wildcardBase != null) {
			indexElement(meta.wildcardBase, element);
		}
	}

	private static void unregisterIndex(IIngredientListElement<?> element, Meta meta) {
		for (String uid : meta.uids) {
			unindexElement(uid, element);
		}
		if (meta.wildcardBase != null) {
			unindexElement(meta.wildcardBase, element);
		}
	}

	private static void indexElement(String uid, IIngredientListElement<?> element) {
		if (uid == null || uid.isEmpty()) {
			return;
		}
		Set<IIngredientListElement<?>> bucket = UID_TO_ELEMENTS.get(uid);
		if (bucket == null) {
			bucket = Collections.newSetFromMap(new IdentityHashMap<IIngredientListElement<?>, Boolean>());
			UID_TO_ELEMENTS.put(uid, bucket);
		}
		bucket.add(element);
	}

	private static void unindexElement(String uid, IIngredientListElement<?> element) {
		if (uid == null || uid.isEmpty()) {
			return;
		}
		Set<IIngredientListElement<?>> bucket = UID_TO_ELEMENTS.get(uid);
		if (bucket == null) {
			return;
		}
		bucket.remove(element);
		if (bucket.isEmpty()) {
			UID_TO_ELEMENTS.remove(uid);
		}
	}

	@SuppressWarnings({"unchecked", "rawtypes"})
	private static Meta build(IIngredientListElement<?> element, IIngredientHelper helper, IngredientFilter filter) {
		Object ingredient = element.getIngredient();
		boolean itemStack = ingredient instanceof ItemStack;
		Set<String> uids = KnowledgeClient.uidsFor(ingredient);
		String wildcardBase = null;
		if (itemStack && ((ItemStack) ingredient).getMetadata() == OreDictionary.WILDCARD_VALUE) {
			wildcardBase = UidResolver.itemWildcardUid((ItemStack) ingredient);
		}
		return new Meta(uids, wildcardBase, itemStack, computeBase(element, helper, filter),
				BASE_EPOCH.get(), helper, element.isVisible());
	}

	@SuppressWarnings({"unchecked", "rawtypes"})
	private static boolean computeBase(IIngredientListElement<?> element, IIngredientHelper helper,
			IngredientFilter filter) {
		try {
			// HEI 用 api-or-runtime 语义；原版 JEI 只有 API 黑名单，降级后语义近似（无运行时黑名单可查）
			return !jeiknowledge$isBlacklisted(((IngredientFilterAccessor) (Object) filter).heik$blacklist(),
					element.getIngredient(), helper)
					&& helper.isIngredientOnServer(element.getIngredient())
					&& (Config.isEditModeEnabled()
							|| !Config.isIngredientOnConfigBlacklist(element.getIngredient(), helper));
		} catch (Throwable t) {

			return false;
		}
	}
}
