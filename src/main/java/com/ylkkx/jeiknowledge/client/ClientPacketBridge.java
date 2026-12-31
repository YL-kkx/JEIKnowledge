package com.ylkkx.jeiknowledge.client;

import com.ylkkx.jeiknowledge.JeiAdvancement;
import com.ylkkx.jeiknowledge.gate.RecipeGate;

import net.minecraft.client.Minecraft;
import net.minecraft.item.ItemStack;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

import java.util.LinkedHashSet;
import java.util.Set;

@SideOnly(Side.CLIENT)
public final class ClientPacketBridge {

    private static Set<String> deferredSync;

    private ClientPacketBridge() {
    }

    public static synchronized void cacheDeferredSync(Set<String> uids) {
        deferredSync = uids == null ? new LinkedHashSet<String>() : new LinkedHashSet<>(uids);
    }

    public static synchronized Set<String> takeDeferredSync() {
        Set<String> result = deferredSync;
        deferredSync = null;
        return result;
    }

    public static void applySync(final Set<String> uids) {
        if (RecipeGate.isBypassAll()) {

            cacheDeferredSync(uids);
            JeiAdvancement.LOGGER.info(
                    "[JEI Advancement] Full sync deferred (creative mode): {} uid(s).",
                    uids == null ? 0 : uids.size());
            return;
        }
        Minecraft mc = Minecraft.getMinecraft();
        if (mc == null) {
            RecipeGate.replaceAll(uids);
            return;
        }
        Runnable task = () -> {

            RecipeGate.replaceAll(uids);
            com.ylkkx.jeiknowledge.knowledge.KnowledgeRegistry.clear();
            KnowledgeClient.onKnowledgeSynced();
        };
        if (mc.isCallingFromMinecraftThread()) {
            task.run();
        } else {
            mc.addScheduledTask(task);
        }
    }

    public static void applyDelta(final Set<String> uids) {
        if (uids == null || uids.isEmpty()) {
            return;
        }
        if (RecipeGate.isBypassAll()) {

            return;
        }
        Minecraft mc = Minecraft.getMinecraft();
        if (mc == null) {
            RecipeGate.unlock(uids);
            return;
        }
        Runnable task = () -> {
            Set<String> added = RecipeGate.unlock(uids);
            if (!added.isEmpty()) {
                KnowledgeClient.refreshIfDirty();
            }
        };
        if (mc.isCallingFromMinecraftThread()) {
            task.run();
        } else {
            mc.addScheduledTask(task);
        }
    }

    public static void applyHints(final ItemStack[] stacks) {
        if (stacks == null || stacks.length == 0) {
            return;
        }
        if (RecipeGate.isBypassAll()) {

            return;
        }
        Minecraft mc = Minecraft.getMinecraft();
        if (mc == null) {

            return;
        }
        Runnable task = () -> {
            for (ItemStack stack : stacks) {
                KnowledgeClient.learnStack(stack);
            }
            KnowledgeClient.flushPending();
            KnowledgeClient.refreshIfDirty();
        };
        if (mc.isCallingFromMinecraftThread()) {
            task.run();
        } else {
            mc.addScheduledTask(task);
        }
    }
}
