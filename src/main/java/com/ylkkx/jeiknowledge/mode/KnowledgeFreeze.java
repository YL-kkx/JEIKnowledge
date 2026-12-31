package com.ylkkx.jeiknowledge.mode;

import net.minecraft.entity.player.EntityPlayer;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public final class KnowledgeFreeze {

    private static volatile boolean clientCreative;

    private static final Map<UUID, int[]> FROZEN = new ConcurrentHashMap<>();

    private KnowledgeFreeze() {
    }

    public static boolean isClientCreative() {
        return clientCreative;
    }

    public static void setClientCreative(boolean creative) {
        clientCreative = creative;
    }

    public static boolean isFrozen(EntityPlayer player) {
        return player != null && FROZEN.containsKey(player.getUniqueID());
    }

    public static boolean isFrozen(UUID playerId) {
        return playerId != null && FROZEN.containsKey(playerId);
    }

    public static void freeze(EntityPlayer player, int[] snapshot) {
        if (player == null) {
            return;
        }
        freeze(player.getUniqueID(), snapshot);
    }

    public static void freeze(UUID playerId, int[] snapshot) {
        if (playerId == null) {
            return;
        }
        FROZEN.put(playerId, snapshot == null ? new int[0] : snapshot.clone());
    }

    public static int[] release(EntityPlayer player) {
        return player == null ? null : release(player.getUniqueID());
    }

    public static int[] release(UUID playerId) {
        return playerId == null ? null : FROZEN.remove(playerId);
    }

    public static void forget(EntityPlayer player) {
        if (player != null) {
            forget(player.getUniqueID());
        }
    }

    public static void forget(UUID playerId) {
        if (playerId != null) {
            FROZEN.remove(playerId);
        }
    }

    public static int frozenCount() {
        return FROZEN.size();
    }

    public static void clearAll() {
        FROZEN.clear();
    }
}
