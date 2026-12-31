package com.ylkkx.jeiknowledge.knowledge.focus;

import com.ylkkx.jeiknowledge.uid.UidResolver;

import net.minecraft.block.Block;
import net.minecraft.item.ItemBlock;
import net.minecraft.item.ItemStack;
import net.minecraftforge.fluids.Fluid;
import net.minecraftforge.fluids.FluidRegistry;
import net.minecraftforge.fluids.FluidStack;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;

public class FluidBlockItemFocusContributor implements ItemFocusContributor {

    @Override
    public String id() {
        return "fluid_block_item";
    }

    @Override
    public int priority() {
        return 90;
    }

    @Override
    public String displayName() {
        return "Fluid block ItemBlock";
    }

    @Override
    public boolean appliesTo(ItemStack stack) {
        return fluidOf(stack) != null;
    }

    @Override
    public Collection<ItemFocus> contribute(ItemStack stack) {
        Fluid fluid = fluidOf(stack);
        if (fluid == null) {
            return Collections.emptyList();
        }
        FluidStack fluidStack = new FluidStack(fluid, Fluid.BUCKET_VOLUME);
        String uid = UidResolver.fluidUid(fluidStack);
        if (uid == null || uid.isEmpty()) {
            return Collections.emptyList();
        }
        Collection<ItemFocus> foci = new ArrayList<>(1);
        foci.add(ItemFocus.withIngredient(ItemFocusKind.FLUID, uid, fluidStack));
        return foci;
    }

    private static Fluid fluidOf(ItemStack stack) {
        if (stack == null || stack.isEmpty() || !(stack.getItem() instanceof ItemBlock)) {
            return null;
        }
        try {
            Block block = ((ItemBlock) stack.getItem()).getBlock();
            return block == null ? null : FluidRegistry.lookupFluidForBlock(block);
        } catch (Throwable ignored) {
            return null;
        }
    }
}
