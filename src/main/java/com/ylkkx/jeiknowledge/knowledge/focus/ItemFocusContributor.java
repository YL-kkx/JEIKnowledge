package com.ylkkx.jeiknowledge.knowledge.focus;

import net.minecraft.item.ItemStack;

import java.util.Collection;

public interface ItemFocusContributor {

    String id();

    default int priority() {
        return 0;
    }

    default String displayName() {
        return id();
    }

    boolean appliesTo(ItemStack stack);

    Collection<ItemFocus> contribute(ItemStack stack);
}
