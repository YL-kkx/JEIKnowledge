package com.ylkkx.jeiknowledge.mode;

import com.ylkkx.jeiknowledge.JeiAdvancement;
import com.ylkkx.jeiknowledge.capability.IKnowledgeProvider;
import com.ylkkx.jeiknowledge.data.KnowledgeData;
import com.ylkkx.jeiknowledge.network.KnowledgeSyncServer;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.PlayerEvent.PlayerLoggedInEvent;
import net.minecraftforge.fml.common.gameevent.PlayerEvent.PlayerLoggedOutEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;

public class KnowledgeModeWatcher {

    @SubscribeEvent
    public void onPlayerTick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        EntityPlayer player = event.player;
        if (player == null || player.world == null || player.world.isRemote) {

            return;
        }
        if (!(player instanceof EntityPlayerMP)) {
            return;
        }
        boolean creative = player.isCreative() || player.isSpectator();
        boolean frozen = KnowledgeFreeze.isFrozen(player);
        if (creative && !frozen) {
            freeze((EntityPlayerMP) player);
        } else if (!creative && frozen) {
            restore((EntityPlayerMP) player);
        }
    }

    @SubscribeEvent
    public void onLoggedIn(PlayerLoggedInEvent event) {
        if (!(event.player instanceof EntityPlayerMP)) {
            return;
        }
        handleLogin((EntityPlayerMP) event.player);
    }

    public static void handleLogin(EntityPlayerMP player) {
        if (player == null || player.world == null || player.world.isRemote) {
            return;
        }
        if (player.isCreative() || player.isSpectator()) {
            if (!KnowledgeFreeze.isFrozen(player)) {
                freeze(player);
            }
        } else {

            KnowledgeFreeze.forget(player);
        }
    }

    @SubscribeEvent
    public void onLoggedOut(PlayerLoggedOutEvent event) {
        if (event.player == null || event.player.world == null || event.player.world.isRemote) {
            return;
        }
        KnowledgeFreeze.forget(event.player);
    }

    @SubscribeEvent
    public void onClone(PlayerEvent.Clone event) {
        EntityPlayer now = event.getEntityPlayer();
        if (now == null || now.world == null || now.world.isRemote) {
            return;
        }
        if (!(now instanceof EntityPlayerMP)) {
            return;
        }
        EntityPlayerMP mp = (EntityPlayerMP) now;
        if ((mp.isCreative() || mp.isSpectator()) && !KnowledgeFreeze.isFrozen(mp)) {
            freeze(mp);
        }
    }

    private static void freeze(EntityPlayerMP player) {
        if (player == null) {
            return;
        }
        int[] snapshot = snapshotOf(player);
        KnowledgeFreeze.freeze(player, snapshot);
        JeiAdvancement.LOGGER.info(
                "[JEI Advancement] Knowledge frozen for {} (creative/spectator mode): {} entr(ies) snapshotted.",
                player.getName(), snapshot.length);
    }

    private static void restore(EntityPlayerMP player) {
        int[] snapshot = KnowledgeFreeze.release(player);
        if (snapshot == null) {
            return;
        }
        IKnowledgeProvider provider = KnowledgeData.getProvider(player);
        if (provider != null) {
            int[] current = provider.getEntryIds();
            if (!java.util.Arrays.equals(current, snapshot)) {
                provider.setIds(snapshot);
                JeiAdvancement.LOGGER.warn(
                        "[JEI Advancement] Knowledge changed while {} was in creative mode "
                                + "({} -> {} entr(ies)); rolled back to the pre-creative snapshot.",
                        player.getName(), current.length, snapshot.length);
            }
        }

        KnowledgeSyncServer.syncFull(player);
        JeiAdvancement.LOGGER.info(
                "[JEI Advancement] Knowledge restored for {} (left creative/spectator mode): {} entr(ies).",
                player.getName(), snapshot.length);
    }

    private static int[] snapshotOf(EntityPlayerMP player) {
        IKnowledgeProvider provider = KnowledgeData.getProvider(player);
        return provider == null ? new int[0] : provider.getEntryIds();
    }
}
