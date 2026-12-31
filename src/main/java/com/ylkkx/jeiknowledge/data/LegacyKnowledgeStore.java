package com.ylkkx.jeiknowledge.data;

import com.ylkkx.jeiknowledge.JeiAdvancement;
import com.ylkkx.jeiknowledge.knowledge.KnowledgeRegistry;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.nbt.NBTTagString;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.World;
import net.minecraft.world.storage.MapStorage;
import net.minecraft.world.storage.WorldSavedData;
import net.minecraftforge.common.util.Constants;

import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

public final class LegacyKnowledgeStore extends WorldSavedData {

    public static final String DATA_NAME = "jeiknowledge";

    private static final String TAG_PLAYERS = "Players";
    private static final String TAG_PLAYER_ID = "Player";
    private static final String TAG_UIDS = "Unlocked";

    private final Map<UUID, Set<String>> unlocked = new HashMap<>();

    public LegacyKnowledgeStore() {
        super(DATA_NAME);
    }

    public LegacyKnowledgeStore(String name) {
        super(name);
    }

    public static LegacyKnowledgeStore loadIfPresent(EntityPlayer player) {
        if (player == null || player.world == null || player.world.isRemote) {
            return null;
        }
        MinecraftServer server = player.getServer();
        World world = server != null ? server.getWorld(0) : player.world;
        if (world == null || world.getMapStorage() == null) {
            return null;
        }
        MapStorage storage = world.getMapStorage();
        return (LegacyKnowledgeStore) storage.getOrLoadData(LegacyKnowledgeStore.class, DATA_NAME);
    }

    public Set<String> take(UUID playerId) {
        if (playerId == null) {
            return Collections.emptySet();
        }
        Set<String> raw = unlocked.remove(playerId);
        if (raw == null || raw.isEmpty()) {
            return Collections.emptySet();
        }
        markDirty();
        Set<String> sane = new LinkedHashSet<>();
        for (String uid : raw) {
            String value = KnowledgeRegistry.sanitizeUid(uid);
            if (value != null) {
                sane.add(value);
            }
        }
        JeiAdvancement.LOGGER.info(
                "[JEI Advancement] Legacy knowledge for {}: {} raw uid(s) -> {} usable; "
                        + "remaining legacy players: {}.",
                playerId, raw.size(), sane.size(), unlocked.size());
        return sane;
    }

    public boolean hasAnyData() {
        for (Set<String> set : unlocked.values()) {
            if (set != null && !set.isEmpty()) {
                return true;
            }
        }
        return false;
    }

    @Override
    public void readFromNBT(NBTTagCompound nbt) {
        unlocked.clear();
        if (nbt == null || nbt.getTagId(TAG_PLAYERS) != Constants.NBT.TAG_LIST) {
            return;
        }
        NBTTagList players = nbt.getTagList(TAG_PLAYERS, Constants.NBT.TAG_COMPOUND);
        for (int i = 0; i < players.tagCount(); i++) {
            NBTTagCompound entry = players.getCompoundTagAt(i);
            if (entry == null || !entry.hasUniqueId(TAG_PLAYER_ID)) {
                continue;
            }
            UUID id = entry.getUniqueId(TAG_PLAYER_ID);
            Set<String> set = new LinkedHashSet<>();
            if (entry.getTagId(TAG_UIDS) == Constants.NBT.TAG_LIST) {
                NBTTagList list = entry.getTagList(TAG_UIDS, Constants.NBT.TAG_STRING);
                for (int j = 0; j < list.tagCount(); j++) {
                    String uid = list.getStringTagAt(j);
                    if (uid != null && !uid.isEmpty()) {
                        set.add(uid);
                    }
                }
            }
            unlocked.put(id, set);
        }
    }

    @Override
    public NBTTagCompound writeToNBT(NBTTagCompound nbt) {
        NBTTagList players = new NBTTagList();
        for (Map.Entry<UUID, Set<String>> e : unlocked.entrySet()) {
            if (e.getValue() == null || e.getValue().isEmpty()) {
                continue;
            }
            NBTTagCompound entry = new NBTTagCompound();
            entry.setUniqueId(TAG_PLAYER_ID, e.getKey());
            NBTTagList list = new NBTTagList();
            for (String uid : e.getValue()) {
                list.appendTag(new NBTTagString(uid));
            }
            entry.setTag(TAG_UIDS, list);
            players.appendTag(entry);
        }
        nbt.setTag(TAG_PLAYERS, players);
        return nbt;
    }
}
