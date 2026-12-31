package com.ylkkx.jeiknowledge.data;

import com.ylkkx.jeiknowledge.JeiAdvancement;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.World;
import net.minecraft.world.storage.MapStorage;
import net.minecraft.world.storage.WorldSavedData;
import net.minecraftforge.common.util.Constants;

import java.util.HashMap;
import java.util.Map;

public final class KnowledgeIdMap extends WorldSavedData {

    public static final String DATA_NAME = "jeiknowledge_ids";

    public static final int VERSION = 1;

    private static final String TAG_VERSION = "Version";
    private static final String TAG_NEXT_ID = "NextId";
    private static final String TAG_ENTRIES = "Entries";
    private static final String TAG_ID = "Id";
    private static final String TAG_UID = "Uid";

    private static final String TAG_LEGACY_UIDS = "Uids";

    private final Map<String, Integer> uidToId = new HashMap<>();
    private final Map<Integer, String> idToUid = new HashMap<>();
    private int nextId = 1;

    public KnowledgeIdMap() {
        super(DATA_NAME);
    }

    public KnowledgeIdMap(String name) {
        super(name);
    }

    public static KnowledgeIdMap get(EntityPlayer player) {
        if (player == null || player.world == null || player.world.isRemote) {
            return null;
        }
        return get(player.getServer(), player.world);
    }

    public static KnowledgeIdMap get(MinecraftServer server, World fallback) {
        World world = server != null ? server.getWorld(0) : null;
        if (world == null) {
            world = fallback;
        }
        if (world == null || world.getMapStorage() == null) {
            return null;
        }
        MapStorage storage = world.getMapStorage();
        KnowledgeIdMap data = (KnowledgeIdMap) storage.getOrLoadData(KnowledgeIdMap.class, DATA_NAME);
        if (data == null) {
            data = new KnowledgeIdMap();
            storage.setData(DATA_NAME, data);
        }
        return data;
    }

    public int idOf(String uid) {
        if (uid == null) {
            return -1;
        }
        Integer id = uidToId.get(uid);
        return id == null ? -1 : id;
    }

    public int assignId(String uid) {
        if (uid == null || uid.isEmpty()) {
            return -1;
        }
        Integer existing = uidToId.get(uid);
        if (existing != null) {
            return existing;
        }
        int id = nextId++;
        uidToId.put(uid, id);
        idToUid.put(id, uid);
        markDirty();
        return id;
    }

    public String uidOf(int id) {
        return idToUid.get(id);
    }

    public int size() {
        return idToUid.size();
    }

    public int getNextId() {
        return nextId;
    }

    @Override
    public void readFromNBT(NBTTagCompound nbt) {
        uidToId.clear();
        idToUid.clear();
        nextId = 1;
        if (nbt == null) {
            return;
        }

        int version = nbt.hasKey(TAG_VERSION) ? nbt.getInteger(TAG_VERSION) : 0;
        switch (version) {
            case 0:

                readLegacyUidList(nbt);
                break;
            case 1:
                readEntryList(nbt);
                break;
            default:
                JeiAdvancement.LOGGER.warn(
                        "[JEI Advancement] Unknown knowledge id map version {} (current {}); "
                                + "reading as v1 best-effort.", version, VERSION);
                readEntryList(nbt);
                break;
        }

        int maxId = 0;
        for (int id : idToUid.keySet()) {
            if (id > maxId) {
                maxId = id;
            }
        }
        nextId = Math.max(nextId, maxId + 1);

        if (version < VERSION) {

            markDirty();
            JeiAdvancement.LOGGER.info(
                    "[JEI Advancement] Knowledge id map migrated v{} -> v{} ({} uid(s)).",
                    version, VERSION, idToUid.size());
        } else {
            JeiAdvancement.LOGGER.info("[JEI Advancement] Knowledge id map loaded: {} uid(s).",
                    idToUid.size());
        }
    }

    private void readEntryList(NBTTagCompound nbt) {
        if (nbt.getTagId(TAG_NEXT_ID) == Constants.NBT.TAG_INT) {
            nextId = Math.max(1, nbt.getInteger(TAG_NEXT_ID));
        }
        if (nbt.getTagId(TAG_ENTRIES) != Constants.NBT.TAG_LIST) {
            return;
        }
        NBTTagList entries = nbt.getTagList(TAG_ENTRIES, Constants.NBT.TAG_COMPOUND);
        for (int i = 0; i < entries.tagCount(); i++) {
            NBTTagCompound entry = entries.getCompoundTagAt(i);
            if (entry == null || !entry.hasKey(TAG_UID) || !entry.hasKey(TAG_ID)) {
                continue;
            }
            String uid = entry.getString(TAG_UID);
            int id = entry.getInteger(TAG_ID);
            if (uid.isEmpty() || id <= 0) {
                continue;
            }
            uidToId.put(uid, id);
            idToUid.put(id, uid);
        }
    }

    private void readLegacyUidList(NBTTagCompound nbt) {
        if (nbt.getTagId(TAG_LEGACY_UIDS) != Constants.NBT.TAG_LIST) {
            return;
        }
        NBTTagList list = nbt.getTagList(TAG_LEGACY_UIDS, Constants.NBT.TAG_STRING);
        for (int i = 0; i < list.tagCount(); i++) {
            String uid = list.getStringTagAt(i);
            if (uid == null || uid.isEmpty()) {
                continue;
            }
            int id = i + 1;
            uidToId.put(uid, id);
            idToUid.put(id, uid);
        }
    }

    @Override
    public NBTTagCompound writeToNBT(NBTTagCompound nbt) {
        nbt.setInteger(TAG_VERSION, VERSION);
        nbt.setInteger(TAG_NEXT_ID, nextId);
        NBTTagList entries = new NBTTagList();
        for (Map.Entry<Integer, String> e : idToUid.entrySet()) {
            NBTTagCompound entry = new NBTTagCompound();
            entry.setInteger(TAG_ID, e.getKey());
            entry.setString(TAG_UID, e.getValue());
            entries.appendTag(entry);
        }
        nbt.setTag(TAG_ENTRIES, entries);
        return nbt;
    }
}
