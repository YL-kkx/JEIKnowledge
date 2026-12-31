package com.ylkkx.jeiknowledge.capability;

import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagIntArray;
import net.minecraftforge.common.util.Constants;

import java.util.Arrays;

public class KnowledgeImpl implements IKnowledgeProvider {

    public static final int NBT_VERSION = 1;

    private static final String TAG_VERSION = "V";
    private static final String TAG_IDS = "Ids";

    private static final int[] EMPTY = new int[0];

    private int[] ids = EMPTY;
    private int size = 0;

    public KnowledgeImpl() {
    }

    @Override
    public boolean knows(int entryId) {
        return indexOf(entryId) >= 0;
    }

    @Override
    public int[] getEntryIds() {
        return size == 0 ? EMPTY : Arrays.copyOf(ids, size);
    }

    @Override
    public int getEntryCount() {
        return size;
    }

    @Override
    public boolean isEmpty() {
        return size == 0;
    }

    private int indexOf(int entryId) {
        if (size == 0) {
            return -1;
        }
        return Arrays.binarySearch(ids, 0, size, entryId);
    }

    @Override
    public int[] addIds(int[] entryIds) {
        if (entryIds == null || entryIds.length == 0) {
            return EMPTY;
        }
        int[] incoming = sortedUnique(entryIds);
        if (incoming.length == 0) {
            return EMPTY;
        }

        int added = 0;
        for (int value : incoming) {
            if (indexOf(value) < 0) {
                added++;
            }
        }
        if (added == 0) {
            return EMPTY;
        }

        int[] merged = new int[size + added];
        int[] addedIds = new int[added];
        int i = 0;
        int j = 0;
        int k = 0;
        int a = 0;
        while (i < size || j < incoming.length) {
            if (j >= incoming.length || (i < size && ids[i] <= incoming[j])) {
                merged[k] = ids[i];

                if (j < incoming.length && ids[i] == incoming[j]) {
                    j++;
                }
                i++;
                k++;
            } else {
                merged[k] = incoming[j];
                addedIds[a++] = incoming[j];
                j++;
                k++;
            }
        }

        this.ids = merged;
        this.size = merged.length;
        return addedIds;
    }

    @Override
    public void setIds(int[] entryIds) {
        int[] next = entryIds == null ? EMPTY : sortedUnique(entryIds);
        this.ids = next.length == 0 ? EMPTY : next;
        this.size = next.length;
    }

    @Override
    public void clear() {
        this.ids = EMPTY;
        this.size = 0;
    }

    private static int[] sortedUnique(int[] raw) {
        int[] copy = new int[raw.length];
        int count = 0;
        for (int value : raw) {
            if (value > 0) {
                copy[count++] = value;
            }
        }
        if (count == 0) {
            return EMPTY;
        }
        if (count < copy.length) {
            copy = Arrays.copyOf(copy, count);
        }
        Arrays.sort(copy);
        int unique = 1;
        for (int i = 1; i < copy.length; i++) {
            if (copy[i] != copy[unique - 1]) {
                copy[unique++] = copy[i];
            }
        }
        return unique == copy.length ? copy : Arrays.copyOf(copy, unique);
    }

    @Override
    public NBTTagCompound serializeNBT() {
        NBTTagCompound tag = new NBTTagCompound();
        tag.setInteger(TAG_VERSION, NBT_VERSION);
        tag.setTag(TAG_IDS, new NBTTagIntArray(getEntryIds()));
        return tag;
    }

    @Override
    public void deserializeNBT(NBTTagCompound nbt) {
        clear();
        if (nbt == null || nbt.getSize() == 0) {
            return;
        }
        int version = nbt.hasKey(TAG_VERSION) ? nbt.getInteger(TAG_VERSION) : 0;

        switch (version) {
            case 0:
            case NBT_VERSION:
            default:
                if (nbt.getTagId(TAG_IDS) == Constants.NBT.TAG_INT_ARRAY) {
                    setIds(nbt.getIntArray(TAG_IDS));
                }
                break;
        }
    }

    @Override
    public String toString() {
        return "KnowledgeImpl{entries=" + size + '}';
    }
}
