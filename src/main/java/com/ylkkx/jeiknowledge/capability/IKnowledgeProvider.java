package com.ylkkx.jeiknowledge.capability;

import net.minecraft.nbt.NBTTagCompound;
import net.minecraftforge.common.util.INBTSerializable;

public interface IKnowledgeProvider extends INBTSerializable<NBTTagCompound> {

    boolean knows(int entryId);

    int[] getEntryIds();

    int getEntryCount();

    int[] addIds(int[] entryIds);

    void setIds(int[] entryIds);

    void clear();

    boolean isEmpty();
}
