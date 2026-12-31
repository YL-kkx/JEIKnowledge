package com.ylkkx.jeiknowledge.config;

import java.io.File;
import java.util.LinkedHashSet;
import java.util.Locale;
import java.util.Set;

import com.ylkkx.jeiknowledge.JeiAdvancement;

import net.minecraftforge.common.config.Configuration;
import net.minecraftforge.fml.common.event.FMLPreInitializationEvent;

public final class JeiConfig {

    public enum InfoCategoryPolicy {

        FOLLOW,

        ALWAYS_VISIBLE,

        ALWAYS_HIDDEN
    }

    public static final String FILE_NAME = "jeiknowledge.cfg";

    private static final String CAT_GATE = "gate";
    private static final String CAT_INFO = "infoCategories";

    private static Configuration config;

    private static boolean gateEnabled = true;

    private static boolean strictSlots = false;

    private static boolean debugGate = false;

    private static boolean hideZeroIngredientRecipes = true;

    private static boolean categoryErrorFailClosed = true;

    private static boolean auditCategories = false;

    private static boolean useOfficialRecipeHiding = true;

    private static InfoCategoryPolicy infoCategoryPolicy = InfoCategoryPolicy.FOLLOW;

    private static final Set<String> INFO_CATEGORIES = new LinkedHashSet<>();

    private JeiConfig() {
    }

    public static synchronized void load(FMLPreInitializationEvent event) {
        if (config != null) {
            return;
        }
        File file = new File(event.getModConfigurationDirectory(), FILE_NAME);
        config = new Configuration(file);
        reload();
    }

    public static synchronized void reload() {
        if (config == null) {
            return;
        }
        try {
            config.load();

            gateEnabled = config.getBoolean("enabled", CAT_GATE, true,
                    "总开关。false = 完全不门控（等价于没装本 mod 的知识系统），仅供排障。");

            strictSlots = config.getBoolean("strictSlots", CAT_GATE, false,
                    "旧模式：每个输入槽的所有候选都必须已解锁才可见。默认 any-input（JEI 对齐）。");

            debugGate = config.getBoolean("debug", CAT_GATE, false,
                    "排障：在日志里逐槽打印配方为什么被隐藏。等价于 -Djeiknowledge.debug.gate=true。");

            hideZeroIngredientRecipes = config.getBoolean("hideZeroIngredientRecipes", CAT_GATE, true,
                    "既没有输入也没有输出的配方是否隐藏。默认 true：这类配方无法证明玩家已经获得对应知识，应该隐藏。"
                            + " 会同时屏蔽 JER 的 mob/villager 信息面板（其 wrapper 没有物品输入，或输入输出列表为空），"
                            + " 以及像 IE 空输入燃料这样的下游异常配方。"
                            + " 若想保留这些信息面板，请改用 infoCategories 白名单 + always_visible。");

            categoryErrorFailClosed = config.getBoolean("categoryErrorFailClosed", CAT_GATE, true,
                    "分类可见性判定抛异常时：true = 判为不可见（摘掉页签），false = 保留页签。");

            auditCategories = config.getBoolean("auditCategories", CAT_GATE, false,
                    "排障：JEI runtime 就绪 / 知识同步后打印一次分类门控审计报告。"
                            + " 日志以 [JEI Advancement][AUDIT] 开头，逐分类给出 SHOWN/HIDDEN/LEAK/EMPTY，"
                            + " 并汇总'疑似被错误放出'的分类及原因，适合 500+ mod 环境定位漏放。"
                            + " 也可用 -Djeiknowledge.audit.categories=true 打开。");

            useOfficialRecipeHiding = config.getBoolean("useOfficialRecipeHiding", CAT_GATE, true,
                    "使用 JEI 官方 hideRecipe/unhideRecipe 做配方门控（推荐）。"
                            + " true = 初始化时批量 hide、学识变化时增量 unhide，打开分类页不再逐条判定；"
                            + " false = 退回旧的查询期过滤，供对比排障。");

            String policy = config.getString("policy", CAT_INFO, "follow",
                    "白名单命中的分类采用哪档策略：follow = 跟随配方判定（默认）；"
                            + "always_visible = 该分类永远可见（旧的兜底行为，用于保留信息面板）；"
                            + "always_hidden = 该分类永远隐藏。",
                    new String[] { "follow", "always_visible", "always_hidden" });
            infoCategoryPolicy = parsePolicy(policy);

            String[] whitelist = config.getStringList("whitelist", CAT_INFO, new String[0],
                    "分类 uid 列表，支持后缀通配（例如 jeresources.* 覆盖整个 JER）。"
                            + " uid 就是 JEI 分类的 getUid()，可在开启 gate.debug 后从日志里查到。"
                            + " 示例：jeresources.mob / jeresources.villager / jeresources.*");
            INFO_CATEGORIES.clear();
            if (whitelist != null) {
                for (String raw : whitelist) {
                    if (raw == null) {
                        continue;
                    }
                    String normalized = raw.trim().toLowerCase(Locale.ROOT);
                    if (!normalized.isEmpty()) {
                        INFO_CATEGORIES.add(normalized);
                    }
                }
            }

            if (config.hasChanged()) {
                config.save();
            }
        } catch (RuntimeException e) {

            JeiAdvancement.LOGGER.warn("[JEI Advancement] Failed to load config {}, using defaults",
                    FILE_NAME, e);
        }

        JeiAdvancement.LOGGER.info(
                "[JEI Advancement] Config: enabled={}, strictSlots={}, hideZeroIngredientRecipes={}, "
                        + "categoryErrorFailClosed={}, infoPolicy={}, infoWhitelist={}",
                gateEnabled, strictSlots, hideZeroIngredientRecipes,
                categoryErrorFailClosed, infoCategoryPolicy, INFO_CATEGORIES);
    }

    private static InfoCategoryPolicy parsePolicy(String value) {
        if (value == null) {
            return InfoCategoryPolicy.FOLLOW;
        }
        String normalized = value.trim().toLowerCase(Locale.ROOT).replace('-', '_');
        if ("always_visible".equals(normalized)) {
            return InfoCategoryPolicy.ALWAYS_VISIBLE;
        }
        if ("always_hidden".equals(normalized)) {
            return InfoCategoryPolicy.ALWAYS_HIDDEN;
        }
        return InfoCategoryPolicy.FOLLOW;
    }

    public static boolean isGateEnabled() {
        return config == null || gateEnabled;
    }

    public static boolean isStrictSlots() {
        return strictSlots;
    }

    public static boolean isDebugGate() {
        return debugGate;
    }

    public static boolean isHideZeroIngredientRecipes() {
        return hideZeroIngredientRecipes;
    }

    public static boolean isCategoryErrorFailClosed() {
        return categoryErrorFailClosed;
    }

    public static boolean isAuditCategories() {
        return auditCategories;
    }

    public static boolean isUseOfficialRecipeHiding() {
        return useOfficialRecipeHiding;
    }

    public static InfoCategoryPolicy policyFor(String categoryUid) {
        if (!gateEnabled || categoryUid == null) {
            return InfoCategoryPolicy.FOLLOW;
        }
        return matches(categoryUid) ? infoCategoryPolicy : InfoCategoryPolicy.FOLLOW;
    }

    public static boolean isInfoCategory(String categoryUid) {
        return categoryUid != null && matches(categoryUid);
    }

    private static boolean matches(String categoryUid) {
        String id = categoryUid.trim().toLowerCase(Locale.ROOT);
        for (String pattern : INFO_CATEGORIES) {
            if (pattern.equals(id)) {
                return true;
            }
            if (pattern.endsWith("*")) {
                String prefix = pattern.substring(0, pattern.length() - 1);
                if (id.startsWith(prefix)) {
                    return true;
                }
            }
        }
        return false;
    }

    public static Set<String> infoCategories() {
        return new LinkedHashSet<>(INFO_CATEGORIES);
    }
}
