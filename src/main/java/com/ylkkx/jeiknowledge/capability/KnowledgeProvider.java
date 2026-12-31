package com.ylkkx.jeiknowledge.capability;

import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.EnumFacing;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.common.capabilities.ICapabilityProvider;
import net.minecraftforge.common.capabilities.ICapabilitySerializable;

public class KnowledgeProvider implements ICapabilityProvider, ICapabilitySerializable<NBTTagCompound> {

    private final IKnowledgeProvider knowledge = new KnowledgeImpl();

    public IKnowledgeProvider getKnowledge() {
        return knowledge;
    }

    @Override
    public boolean hasCapability(Capability<?> capability, EnumFacing facing) {
        Capability<IKnowledgeProvider> target = KnowledgeCapability.get();
        return target != null && capability == target;
    }

    @Override
    public <T> T getCapability(Capability<T> capability, EnumFacing facing) {
        Capability<IKnowledgeProvider> target = KnowledgeCapability.get();
        if (target == null || capability != target) {
            return null;
        }
        return target.cast(knowledge);
    }

    @Override
    public NBTTagCompound serializeNBT() {
        return knowledge.serializeNBT();
    }

    @Override
    public void deserializeNBT(NBTTagCompound nbt) {
        knowledge.deserializeNBT(nbt);
    }
}
