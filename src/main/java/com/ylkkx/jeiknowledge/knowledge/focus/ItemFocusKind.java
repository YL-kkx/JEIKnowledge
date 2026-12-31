package com.ylkkx.jeiknowledge.knowledge.focus;

public enum ItemFocusKind {

    FLUID("fluid:", "流体"),

    ENCHANTMENT("enchantment:", "附魔"),

    ENTITY("entity:", "实体");

    private final String uidPrefix;
    private final String label;

    ItemFocusKind(String uidPrefix, String label) {
        this.uidPrefix = uidPrefix;
        this.label = label;
    }

    public String uidPrefix() {
        return uidPrefix;
    }

    public String label() {
        return label;
    }

    public boolean matches(String uid) {
        return uid != null && uid.startsWith(uidPrefix);
    }
}
