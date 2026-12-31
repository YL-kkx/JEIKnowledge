package com.ylkkx.jeiknowledge;

import com.ylkkx.jeiknowledge.capability.KnowledgeCapability;
import com.ylkkx.jeiknowledge.client.KnowledgeClient;
import com.ylkkx.jeiknowledge.config.JeiConfig;
import com.ylkkx.jeiknowledge.data.KnowledgeData;
import com.ylkkx.jeiknowledge.mode.KnowledgeFreeze;
import com.ylkkx.jeiknowledge.mode.KnowledgeModeWatcher;
import com.ylkkx.jeiknowledge.network.KnowledgeSyncServer;
import com.ylkkx.jeiknowledge.network.PacketHandler;
import com.ylkkx.jeiknowledge.trigger.ServerTriggerHandler;
import com.ylkkx.jeiknowledge.trigger.TriggerHandler;

import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.event.FMLInitializationEvent;
import net.minecraftforge.fml.common.event.FMLPreInitializationEvent;
import net.minecraftforge.fml.common.event.FMLServerStartingEvent;
import net.minecraftforge.fml.common.event.FMLServerStoppedEvent;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.PlayerEvent.PlayerLoggedInEvent;
import net.minecraftforge.fml.common.gameevent.PlayerEvent.PlayerLoggedOutEvent;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

@Mod(modid = JeiAdvancement.MODID, name = JeiAdvancement.NAME,
        version = JeiAdvancement.VERSION,
        dependencies = "required-after:jei",
        acceptedMinecraftVersions = "[1.12.2]")
@Mod.EventBusSubscriber(modid = JeiAdvancement.MODID)
public class JeiAdvancement {

    public static final String MODID = "jeiknowledge";
    public static final String NAME = "JEIKnowledge";
    public static final String VERSION = "1.0.0";

    public static final Logger LOGGER = LogManager.getLogger(MODID);

    @Mod.Instance(MODID)
    public static JeiAdvancement instance;

    @Mod.EventHandler
    public void preInit(FMLPreInitializationEvent event) {

        JeiConfig.load(event);
        PacketHandler.init();

        KnowledgeCapability.register();

        MinecraftForge.EVENT_BUS.register(new TriggerHandler());
        MinecraftForge.EVENT_BUS.register(new ServerTriggerHandler());

        MinecraftForge.EVENT_BUS.register(new KnowledgeModeWatcher());
        LOGGER.info("[JEI Advancement] Pre-init complete. Network + trigger handlers registered.");
    }

    @Mod.EventHandler
    public void init(FMLInitializationEvent event) {
        LOGGER.info("[JEI Advancement] Init complete. Knowledge starts empty.");
    }

    @Mod.EventHandler
    public void serverStarting(FMLServerStartingEvent event) {
        LOGGER.info("[JEI Advancement] Server starting. Knowledge store ready for players.");
    }

    @Mod.EventHandler
    public void serverStopped(FMLServerStoppedEvent event) {
        KnowledgeFreeze.clearAll();
    }

    @SubscribeEvent
    public static void onPlayerLoggedIn(PlayerLoggedInEvent event) {
        if (!(event.player instanceof EntityPlayerMP)) {
            return;
        }
        int migrated = KnowledgeData.migrateLegacy(event.player);

        KnowledgeModeWatcher.handleLogin((EntityPlayerMP) event.player);
        KnowledgeSyncServer.syncFull((EntityPlayerMP) event.player);
        LOGGER.info("[JEI Advancement] Synced {} knowledge entr(ies) to {} (legacy migrated: {}).",
                KnowledgeData.getUnlockedCount(event.player), event.player.getName(), migrated);
    }

    @SubscribeEvent
    public static void onPlayerClone(PlayerEvent.Clone event) {
        KnowledgeData.copy(event.getOriginal(), event.getEntityPlayer());
        if (event.getEntityPlayer() instanceof EntityPlayerMP) {
            KnowledgeSyncServer.syncFull((EntityPlayerMP) event.getEntityPlayer());
        }
    }

    @SubscribeEvent
    public static void onPlayerLoggedOut(PlayerLoggedOutEvent event) {
        if (event.player != null && event.player.world != null && event.player.world.isRemote) {
            KnowledgeClient.resetClientKnowledge();
        }
    }
}
