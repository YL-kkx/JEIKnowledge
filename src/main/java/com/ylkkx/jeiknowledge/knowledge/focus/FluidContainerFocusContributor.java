package com.ylkkx.jeiknowledge.knowledge.focus;

import com.ylkkx.jeiknowledge.uid.UidResolver;

import net.minecraft.item.ItemStack;
import net.minecraftforge.fluids.FluidStack;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;

public class FluidContainerFocusContributor implements ItemFocusContributor {

    @Override
    public String id() {
        return "fluid_container";
    }

    @Override
    public int priority() {
        return 100;
    }

    @Override
    public String displayName() {
        return "Liquid bucket / fluid container";
    }

    @Override
    public boolean appliesTo(ItemStack stack) {
        return UidResolver.fluidOfContainer(stack) != null;
    }

    @Override
    public Collection<ItemFocus> contribute(ItemStack stack) {
        FluidStack fluid = UidResolver.fluidOfContainer(stack);
        if (fluid == null || fluid.getFluid() == null) {

            return Collections.emptyList();
        }
        String uid = UidResolver.fluidUid(fluid);
        if (uid == null || uid.isEmpty()) {
            return Collections.emptyList();
        }
        Collection<ItemFocus> foci = new ArrayList<>(1);

        foci.add(ItemFocus.withIngredient(ItemFocusKind.FLUID, uid, fluid));
        return foci;
    }
}
