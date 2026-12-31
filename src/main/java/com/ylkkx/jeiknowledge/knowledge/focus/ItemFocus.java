package com.ylkkx.jeiknowledge.knowledge.focus;

public final class ItemFocus {

    private final ItemFocusKind kind;
    private final String uid;
    private final Object jeiIngredient;

    private ItemFocus(ItemFocusKind kind, String uid, Object jeiIngredient) {
        if (kind == null) {
            throw new IllegalArgumentException("kind must not be null");
        }
        if (uid == null || uid.isEmpty()) {
            throw new IllegalArgumentException("uid must not be empty");
        }
        this.kind = kind;
        this.uid = uid;
        this.jeiIngredient = jeiIngredient;
    }

    public static ItemFocus of(ItemFocusKind kind, String uid) {
        return new ItemFocus(kind, uid, null);
    }

    public static ItemFocus withIngredient(ItemFocusKind kind, String uid, Object jeiIngredient) {
        return new ItemFocus(kind, uid, jeiIngredient);
    }

    public ItemFocusKind getKind() {
        return kind;
    }

    public String getUid() {
        return uid;
    }

    public Object getJeiIngredient() {
        return jeiIngredient;
    }

    public boolean hasJeiIngredient() {
        return jeiIngredient != null;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (!(o instanceof ItemFocus)) {
            return false;
        }
        ItemFocus other = (ItemFocus) o;
        return kind == other.kind && uid.equals(other.uid);
    }

    @Override
    public int hashCode() {
        return 31 * kind.hashCode() + uid.hashCode();
    }

    @Override
    public String toString() {
        return "ItemFocus{" + kind + ", '" + uid + "'}";
    }
}
