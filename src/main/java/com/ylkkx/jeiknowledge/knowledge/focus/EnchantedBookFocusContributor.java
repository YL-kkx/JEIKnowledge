package com.ylkkx.jeiknowledge.knowledge.focus;

import com.ylkkx.jeiknowledge.uid.UidResolver;

import net.minecraft.enchantment.EnchantmentData;
import net.minecraft.item.ItemEnchantedBook;
import net.minecraft.item.ItemStack;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.List;

public class EnchantedBookFocusContributor implements ItemFocusContributor {

    @Override
    public String id() {
        return "enchanted_book";
    }

    @Override
    public int priority() {
        return 80;
    }

    @Override
    public String displayName() {
        return "Enchanted book";
    }

    @Override
    public boolean appliesTo(ItemStack stack) {
        return stack != null && !stack.isEmpty()
                && stack.getItem() instanceof ItemEnchantedBook
                && stack.hasTagCompound();
    }

    @Override
    public Collection<ItemFocus> contribute(ItemStack stack) {
        List<EnchantmentData> stored = UidResolver.enchantedBookData(stack);
        if (stored.isEmpty()) {
            return Collections.emptyList();
        }
        Collection<ItemFocus> foci = new ArrayList<>(stored.size());
        for (EnchantmentData data : stored) {
            String uid = UidResolver.enchantUid(data);
            if (uid == null || uid.isEmpty()) {
                continue;
            }

            foci.add(ItemFocus.withIngredient(ItemFocusKind.ENCHANTMENT, uid, data));
        }
        return foci;
    }
}
