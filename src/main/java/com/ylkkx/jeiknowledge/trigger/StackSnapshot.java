package com.ylkkx.jeiknowledge.trigger;

import net.minecraft.item.ItemStack;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

public final class StackSnapshot {

    private static final ItemStack[] EMPTY = new ItemStack[0];

    private ItemStack[] previous = EMPTY;

    public void reset() {
        previous = EMPTY;
    }

    public List<ItemStack> diff(ItemStack[] current) {
        ItemStack[] before = previous;
        ItemStack[] now = current == null ? EMPTY : current;

        previous = Arrays.copyOf(now, now.length);

        List<ItemStack> changed = null;
        for (int i = 0; i < now.length; i++) {
            ItemStack stack = now[i];
            ItemStack old = i < before.length ? before[i] : null;
            if (stack == old) {

                continue;
            }
            if (stack == null || stack.isEmpty()) {

                continue;
            }
            if (changed == null) {
                changed = new ArrayList<>(4);
            }
            changed.add(stack);
        }
        return changed == null ? Collections.<ItemStack>emptyList() : changed;
    }
}
