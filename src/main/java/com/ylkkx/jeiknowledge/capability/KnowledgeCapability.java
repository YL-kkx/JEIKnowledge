package com.ylkkx.jeiknowledge.capability;

import com.ylkkx.jeiknowledge.JeiAdvancement;

import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.nbt.NBTBase;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.common.capabilities.CapabilityInject;
import net.minecraftforge.common.capabilities.CapabilityManager;
import net.minecraftforge.event.AttachCapabilitiesEvent;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;

import javax.annotation.Nullable;

public final class KnowledgeCapability {

    public static final ResourceLocation NAME = new ResourceLocation(JeiAdvancement.MODID, "knowledge");

    @CapabilityInject(IKnowledgeProvider.class)
    private static Capability<IKnowledgeProvider> KNOWLEDGE = null;

    private static final Capability.IStorage<IKnowledgeProvider> STORAGE =
            new Capability.IStorage<IKnowledgeProvider>() {
                @Override
                public NBTBase writeNBT(Capability<IKnowledgeProvider> capability,
                                        IKnowledgeProvider instance, EnumFacing side) {
                    return instance.serializeNBT();
                }

                @Override
                public void readNBT(Capability<IKnowledgeProvider> capability,
                                    IKnowledgeProvider instance, EnumFacing side, NBTBase nbt) {
                    instance.deserializeNBT(nbt instanceof NBTTagCompound ? (NBTTagCompound) nbt
                            : new NBTTagCompound());
                }
            };

    private KnowledgeCapability() {
    }

    public static void register() {

        CapabilityManager.INSTANCE.register(IKnowledgeProvider.class, STORAGE, KnowledgeImpl::new);
        if (KNOWLEDGE == null) {
            JeiAdvancement.LOGGER.error(
                    "[JEI Advancement] Knowledge capability was not injected; capability features disabled.");
            return;
        }
        MinecraftForge.EVENT_BUS.register(KnowledgeCapability.class);
        JeiAdvancement.LOGGER.info("[JEI Advancement] Knowledge capability registered as {}", NAME);
    }

    @Nullable
    public static Capability<IKnowledgeProvider> get() {
        return KNOWLEDGE;
    }

    @SubscribeEvent
    public static void onAttachCapabilities(AttachCapabilitiesEvent<Entity> event) {
        if (KNOWLEDGE == null) {
            return;
        }
        Entity entity = event.getObject();
        if (!(entity instanceof EntityPlayer)) {
            return;
        }
        event.addCapability(NAME, new KnowledgeProvider());
    }

    @Nullable
    public static IKnowledgeProvider getProvider(@Nullable EntityPlayer player) {
        if (player == null || KNOWLEDGE == null) {
            return null;
        }
        return player.getCapability(KNOWLEDGE, null);
    }
}
