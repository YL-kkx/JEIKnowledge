package com.ylkkx.jeiknowledge.client;

import com.ylkkx.jeiknowledge.JeiAdvancement;
import com.ylkkx.jeiknowledge.config.JeiConfig;

import net.minecraftforge.fml.client.event.ConfigChangedEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

@SideOnly(Side.CLIENT)
@Mod.EventBusSubscriber(modid = JeiAdvancement.MODID, value = Side.CLIENT)
public final class ClientConfigReloader {

    private ClientConfigReloader() {
    }

    @SubscribeEvent
    public static void onConfigChanged(ConfigChangedEvent.OnConfigChangedEvent event) {
        if (event == null || !JeiAdvancement.MODID.equals(event.getModID())) {
            return;
        }
        JeiConfig.reload();
        KnowledgeClient.applyGateConfig();
        JeiAdvancement.LOGGER.info("[JEI Advancement] Config reloaded, gate caches cleared.");
    }
}
