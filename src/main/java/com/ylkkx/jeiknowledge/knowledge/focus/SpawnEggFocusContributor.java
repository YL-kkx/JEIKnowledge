package com.ylkkx.jeiknowledge.knowledge.focus;

import com.ylkkx.jeiknowledge.uid.UidResolver;

import net.minecraft.item.ItemMonsterPlacer;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ResourceLocation;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;

public class SpawnEggFocusContributor implements ItemFocusContributor {

    @Override
    public String id() {
        return "spawn_egg";
    }

    @Override
    public int priority() {
        return 70;
    }

    @Override
    public String displayName() {
        return "Spawn egg";
    }

    @Override
    public boolean appliesTo(ItemStack stack) {
        return entityOf(stack) != null;
    }

    @Override
    public Collection<ItemFocus> contribute(ItemStack stack) {
        ResourceLocation entity = entityOf(stack);
        if (entity == null) {
            return Collections.emptyList();
        }
        String uid = UidResolver.entityUid(entity);
        if (uid == null || uid.isEmpty()) {
            return Collections.emptyList();
        }
        Collection<ItemFocus> foci = new ArrayList<>(1);

        foci.add(ItemFocus.of(ItemFocusKind.ENTITY, uid));
        return foci;
    }

    private static ResourceLocation entityOf(ItemStack stack) {
        if (stack == null || stack.isEmpty()) {
            return null;
        }
        try {
            return ItemMonsterPlacer.getNamedIdFrom(stack);
        } catch (Throwable ignored) {
            return null;
        }
    }
}
