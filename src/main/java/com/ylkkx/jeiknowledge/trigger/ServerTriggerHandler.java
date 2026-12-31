package com.ylkkx.jeiknowledge.trigger;

import com.ylkkx.jeiknowledge.mode.KnowledgeFreeze;
import com.ylkkx.jeiknowledge.network.PacketHandler;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.inventory.Container;
import net.minecraft.inventory.Slot;
import net.minecraft.item.ItemStack;
import net.minecraftforge.event.entity.player.PlayerContainerEvent;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.PlayerEvent;

import java.util.ArrayList;
import java.util.List;

public class ServerTriggerHandler {

    private static final int MAX_HINT_STACKS = 32;

    @SubscribeEvent
    public void onItemPickup(PlayerEvent.ItemPickupEvent event) {
        hintSingle(event.player, event.getStack());
    }

    @SubscribeEvent
    public void onItemCrafted(PlayerEvent.ItemCraftedEvent event) {
        hintSingle(event.player, event.crafting);
    }

    @SubscribeEvent
    public void onItemSmelted(PlayerEvent.ItemSmeltedEvent event) {
        hintSingle(event.player, event.smelting);
    }

    @SubscribeEvent
    public void onContainerOpen(PlayerContainerEvent.Open event) {

        EntityPlayer player = event.getEntityPlayer();
        if (!isServerPlayer(player) || KnowledgeFreeze.isFrozen(player)) {

            return;
        }
        Container container = event.getContainer();
        if (container == null || container.inventorySlots == null) {
            return;
        }
        List<ItemStack> hints = new ArrayList<>();
        for (Slot slot : container.inventorySlots) {
            if (hints.size() >= MAX_HINT_STACKS) {
                break;
            }

            if (slot == null || slot.inventory == player.inventory) {
                continue;
            }
            ItemStack stack = slot.getStack();
            if (stack.isEmpty()) {
                continue;
            }
            hints.add(stack.copy());
        }
        sendHints(player, hints);
    }

    private void hintSingle(EntityPlayer player, ItemStack stack) {
        if (stack == null || stack.isEmpty() || !isServerPlayer(player)
                || KnowledgeFreeze.isFrozen(player)) {
            return;
        }
        List<ItemStack> hints = new ArrayList<>(1);

        hints.add(stack.copy());
        sendHints(player, hints);
    }

    private void sendHints(EntityPlayer player, List<ItemStack> hints) {
        if (hints == null || hints.isEmpty()) {
            return;
        }
        PacketHandler.sendLearnHints((EntityPlayerMP) player, hints.toArray(new ItemStack[0]));
    }

    private boolean isServerPlayer(EntityPlayer player) {
        return player instanceof EntityPlayerMP && player.world != null && !player.world.isRemote;
    }
}
