package com.ylkkx.jeiknowledge.data;

import com.ylkkx.jeiknowledge.JeiAdvancement;
import com.ylkkx.jeiknowledge.capability.IKnowledgeProvider;
import com.ylkkx.jeiknowledge.capability.KnowledgeCapability;
import com.ylkkx.jeiknowledge.knowledge.KnowledgeRegistry;
import com.ylkkx.jeiknowledge.mode.KnowledgeFreeze;
import com.ylkkx.jeiknowledge.network.KnowledgeSyncServer;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;

import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.Set;

public final class KnowledgeData {

    private KnowledgeData() {
    }

    public static IKnowledgeProvider getProvider(EntityPlayer player) {
        return KnowledgeCapability.getProvider(player);
    }

    public static Set<String> getUnlocked(EntityPlayer player) {
        if (player == null || player.world == null || player.world.isRemote) {
            return Collections.emptySet();
        }
        IKnowledgeProvider provider = getProvider(player);
        KnowledgeIdMap map = KnowledgeIdMap.get(player);
        if (provider == null || map == null) {
            return Collections.emptySet();
        }
        int[] ids = provider.getEntryIds();
        Set<String> uids = new LinkedHashSet<>(Math.max(16, ids.length));
        int orphans = 0;
        for (int id : ids) {
            String uid = map.uidOf(id);
            if (uid == null) {
                orphans++;
                continue;
            }
            uids.add(uid);
        }
        if (orphans > 0) {
            JeiAdvancement.LOGGER.warn(
                    "[JEI Advancement] {} knowledge entr(ies) of {} have no uid in the id map "
                            + "(damaged jeiknowledge_ids.dat?); they are skipped.",
                    orphans, player.getName());
        }
        return uids;
    }

    public static int getUnlockedCount(EntityPlayer player) {
        IKnowledgeProvider provider = getProvider(player);
        return provider == null ? 0 : provider.getEntryCount();
    }

    public static int unlock(EntityPlayer player, Collection<String> uids) {
        if (player == null || player.world == null || player.world.isRemote) {
            return 0;
        }
        if (KnowledgeFreeze.isFrozen(player)) {

            JeiAdvancement.LOGGER.debug(
                    "[JEI Advancement] Unlock request dropped for {} (creative mode, knowledge frozen).",
                    player.getName());
            return 0;
        }
        IKnowledgeProvider provider = getProvider(player);
        KnowledgeIdMap map = KnowledgeIdMap.get(player);
        if (provider == null || map == null || uids == null || uids.isEmpty()) {
            return 0;
        }
        int[] ids = resolveIds(map, uids, true);
        if (ids.length == 0) {
            return 0;
        }
        int[] added = provider.addIds(ids);
        if (added.length == 0) {
            return 0;
        }

        if (player instanceof EntityPlayerMP) {
            KnowledgeSyncServer.sendDelta((EntityPlayerMP) player, added, map);
        }
        return added.length;
    }

    public static void setUnlocked(EntityPlayer player, Collection<String> uids) {
        if (player == null || player.world == null || player.world.isRemote) {
            return;
        }
        if (KnowledgeFreeze.isFrozen(player)) {

            return;
        }
        IKnowledgeProvider provider = getProvider(player);
        KnowledgeIdMap map = KnowledgeIdMap.get(player);
        if (provider == null || map == null) {
            return;
        }
        provider.setIds(resolveIds(map, uids, true));
    }

    public static void copy(EntityPlayer from, EntityPlayer to) {
        if (from == null || to == null) {
            return;
        }
        IKnowledgeProvider source = getProvider(from);
        IKnowledgeProvider target = getProvider(to);
        if (source == null || target == null) {
            return;
        }
        target.deserializeNBT(source.serializeNBT());
        JeiAdvancement.LOGGER.info("[JEI Advancement] Copied {} knowledge entr(ies) to {}.",
                target.getEntryCount(), to.getName());
    }

    public static int migrateLegacy(EntityPlayer player) {
        if (player == null || player.world == null || player.world.isRemote) {
            return 0;
        }
        LegacyKnowledgeStore legacy = LegacyKnowledgeStore.loadIfPresent(player);
        if (legacy == null) {
            return 0;
        }
        Set<String> uids = legacy.take(player.getUniqueID());
        if (uids.isEmpty()) {
            return 0;
        }
        IKnowledgeProvider provider = getProvider(player);
        KnowledgeIdMap map = KnowledgeIdMap.get(player);
        if (provider == null || map == null) {
            return 0;
        }
        int[] added = provider.addIds(resolveIds(map, uids, true));
        JeiAdvancement.LOGGER.info(
                "[JEI Advancement] Migrated {} legacy knowledge entr(ies) into capability for {}.",
                added.length, player.getName());
        return added.length;
    }

    private static int[] resolveIds(KnowledgeIdMap map, Collection<String> uids, boolean create) {
        if (uids == null || uids.isEmpty()) {
            return new int[0];
        }
        Set<Integer> ids = new LinkedHashSet<>(Math.max(16, uids.size()));
        for (String raw : uids) {

            String uid = KnowledgeRegistry.sanitizeUid(raw);
            if (uid == null) {
                continue;
            }
            int id = create ? map.assignId(uid) : map.idOf(uid);
            if (id > 0) {
                ids.add(id);
            }
        }
        int[] result = new int[ids.size()];
        int i = 0;
        for (Integer id : ids) {
            result[i++] = id;
        }
        return result;
    }
}
