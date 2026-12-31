package com.ylkkx.jeiknowledge.network;

import com.ylkkx.jeiknowledge.JeiAdvancement;
import com.ylkkx.jeiknowledge.capability.IKnowledgeProvider;
import com.ylkkx.jeiknowledge.capability.KnowledgeCapability;
import com.ylkkx.jeiknowledge.data.KnowledgeIdMap;
import com.ylkkx.jeiknowledge.mode.KnowledgeFreeze;

import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraftforge.fml.common.network.simpleimpl.SimpleNetworkWrapper;

import java.util.concurrent.atomic.AtomicInteger;

public final class KnowledgeSyncServer {

    public static final int DICT_BATCH = 400;

    public static final int SNAPSHOT_BATCH = 512;

    private static final AtomicInteger SESSION = new AtomicInteger(0);

    private KnowledgeSyncServer() {
    }

    public static void syncFull(EntityPlayerMP player) {
        SimpleNetworkWrapper wrapper = PacketHandler.getWrapper();
        if (wrapper == null || player == null) {
            return;
        }
        if (KnowledgeFreeze.isFrozen(player)) {

            JeiAdvancement.LOGGER.debug(
                    "[JEI Advancement] Full knowledge sync skipped for {} (creative mode).",
                    player.getName());
            return;
        }
        IKnowledgeProvider provider = KnowledgeCapability.getProvider(player);
        KnowledgeIdMap map = KnowledgeIdMap.get(player);
        if (provider == null || map == null) {
            JeiAdvancement.LOGGER.warn("[JEI Advancement] Cannot sync knowledge to {}: "
                    + "capability or id map missing.", player.getName());
            return;
        }

        int session = SESSION.incrementAndGet();
        int[] ids = provider.getEntryIds();

        int known = 0;
        int[] dictIds = new int[ids.length];
        String[] dictUids = new String[ids.length];
        for (int id : ids) {
            String uid = map.uidOf(id);
            if (uid == null) {
                continue;
            }
            dictIds[known] = id;
            dictUids[known] = uid;
            known++;
        }

        int dictBatches = Math.max(1, (known + DICT_BATCH - 1) / DICT_BATCH);
        for (int batch = 0; batch < dictBatches; batch++) {
            int from = batch * DICT_BATCH;
            int to = Math.min(known, from + DICT_BATCH);
            wrapper.sendTo(new PacketHandler.KnowledgeDictionaryPacket(
                    session, known, batch, dictIds, dictUids, from, to,
                    batch == dictBatches - 1), player);
        }

        int snapshotBatches = Math.max(1, (known + SNAPSHOT_BATCH - 1) / SNAPSHOT_BATCH);
        for (int batch = 0; batch < snapshotBatches; batch++) {
            int from = batch * SNAPSHOT_BATCH;
            int to = Math.min(known, from + SNAPSHOT_BATCH);
            int[] slice = new int[to - from];
            System.arraycopy(dictIds, from, slice, 0, slice.length);
            wrapper.sendTo(new PacketHandler.KnowledgeSnapshotPacket(
                    session, known, batch, slice.length, IdCodec.encodeDelta(slice),
                    batch == snapshotBatches - 1), player);
        }

        JeiAdvancement.LOGGER.info(
                "[JEI Advancement] Streamed knowledge to {}: {} entr(ies) in {} dict + {} snapshot packet(s).",
                player.getName(), known, dictBatches, snapshotBatches);
    }

    public static void sendDelta(EntityPlayerMP player, int[] addedIds, KnowledgeIdMap map) {
        SimpleNetworkWrapper wrapper = PacketHandler.getWrapper();
        if (wrapper == null || player == null || addedIds == null || addedIds.length == 0 || map == null) {
            return;
        }
        if (KnowledgeFreeze.isFrozen(player)) {

            return;
        }
        int batches = (addedIds.length + SNAPSHOT_BATCH - 1) / SNAPSHOT_BATCH;
        for (int batch = 0; batch < batches; batch++) {
            int from = batch * SNAPSHOT_BATCH;
            int to = Math.min(addedIds.length, from + SNAPSHOT_BATCH);
            int[] slice = new int[to - from];
            int[] pairIds = new int[to - from];
            String[] pairUids = new String[to - from];
            int pairs = 0;
            for (int i = 0; i < slice.length; i++) {
                int id = addedIds[from + i];
                slice[i] = id;
                String uid = map.uidOf(id);
                if (uid != null) {
                    pairIds[pairs] = id;
                    pairUids[pairs] = uid;
                    pairs++;
                }
            }
            wrapper.sendTo(new PacketHandler.KnowledgeDeltaPacket(
                    slice.length, IdCodec.encodeDelta(slice),
                    pairs, pairIds, pairUids, 0, pairs), player);
        }
    }
}
