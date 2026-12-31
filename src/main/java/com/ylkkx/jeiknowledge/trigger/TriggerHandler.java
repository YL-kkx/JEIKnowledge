package com.ylkkx.jeiknowledge.trigger;

import com.ylkkx.jeiknowledge.client.KnowledgeClient;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.InventoryPlayer;
import net.minecraft.inventory.Container;
import net.minecraft.inventory.Slot;
import net.minecraft.item.ItemStack;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

import java.util.List;

public class TriggerHandler {

    private static final int INVENTORY_SCAN_INTERVAL = 20;

    private final StackSnapshot containerSnapshot = new StackSnapshot();

    private final StackSnapshot inventorySnapshot = new StackSnapshot();

    private EntityPlayer trackedPlayer;

    private Container trackedContainer;

    private ItemStack trackedCarried;

    private static volatile boolean rescanRequested = true;

    private static volatile boolean silentRebaseRequested;

    public static void requestFullRescan() {
        rescanRequested = true;
    }

    public static void requestSilentRebaseline() {
        silentRebaseRequested = true;
    }

    @SubscribeEvent
    public void onPlayerTick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || event.player == null) {
            return;
        }
        if (!event.player.world.isRemote) {

            return;
        }
        EntityPlayer player = event.player;

        KnowledgeClient.tickIngredientRefresh();

        if (KnowledgeClient.updateCreativeBypass()) {

            trackedPlayer = player;
            return;
        }

        if (silentRebaseRequested) {
            silentRebaseRequested = false;
            rescanRequested = false;
            resetTracking(player);
            rebaseline(player);
            KnowledgeClient.flushPending();
            KnowledgeClient.refreshIfDirty();
            return;
        }
        if (player != trackedPlayer || rescanRequested) {
            rescanRequested = false;
            resetTracking(player);
        }

        scanContainerSlots(player);

        scanCarriedStack(player);

        if (player.ticksExisted % INVENTORY_SCAN_INTERVAL == 0) {
            scanInventory(player);
        }

        KnowledgeClient.flushPending();
        KnowledgeClient.refreshIfDirty();
    }

    @SideOnly(Side.CLIENT)
    private void resetTracking(EntityPlayer player) {
        trackedPlayer = player;
        trackedContainer = null;
        trackedCarried = null;
        containerSnapshot.reset();
        inventorySnapshot.reset();
    }

    @SideOnly(Side.CLIENT)
    private void scanContainerSlots(EntityPlayer player) {
        Container open = player.openContainer;
        if (open == null || open.inventorySlots == null) {
            trackedContainer = null;
            return;
        }
        if (open != trackedContainer) {

            trackedContainer = open;
            containerSnapshot.reset();
        }
        List<Slot> slots = open.inventorySlots;
        int size = slots.size();
        ItemStack[] current = new ItemStack[size];
        for (int i = 0; i < size; i++) {
            Slot slot = slots.get(i);
            if (slot != null) {
                current[i] = slot.getStack();
            }
        }
        learnAll(containerSnapshot.diff(current));
    }

    @SideOnly(Side.CLIENT)
    private void scanCarriedStack(EntityPlayer player) {
        ItemStack carried = player.inventory.getItemStack();
        if (carried == trackedCarried) {
            return;
        }
        trackedCarried = carried;
        learnStack(carried);
    }

    @SideOnly(Side.CLIENT)
    private void scanInventory(EntityPlayer player) {
        InventoryPlayer inventory = player.inventory;
        int size = inventory.getSizeInventory();
        ItemStack[] current = new ItemStack[size];
        for (int i = 0; i < size; i++) {
            current[i] = inventory.getStackInSlot(i);
        }
        learnAll(inventorySnapshot.diff(current));
    }

    @SideOnly(Side.CLIENT)
    private void rebaseline(EntityPlayer player) {
        Container open = player.openContainer;
        if (open != null && open.inventorySlots != null) {
            trackedContainer = open;
            List<Slot> slots = open.inventorySlots;
            int size = slots.size();
            ItemStack[] current = new ItemStack[size];
            for (int i = 0; i < size; i++) {
                Slot slot = slots.get(i);
                if (slot != null) {
                    current[i] = slot.getStack();
                }
            }

            primeAll(containerSnapshot.diff(current));
        }
        trackedCarried = player.inventory.getItemStack();
        InventoryPlayer inventory = player.inventory;
        int size = inventory.getSizeInventory();
        ItemStack[] current = new ItemStack[size];
        for (int i = 0; i < size; i++) {
            current[i] = inventory.getStackInSlot(i);
        }
        primeAll(inventorySnapshot.diff(current));
    }

    @SideOnly(Side.CLIENT)
    private void primeAll(List<ItemStack> stacks) {
        if (stacks == null || stacks.isEmpty()) {
            return;
        }
        for (ItemStack stack : stacks) {
            KnowledgeClient.primeStack(stack);
        }
    }

    private void learnAll(List<ItemStack> stacks) {
        if (stacks == null || stacks.isEmpty()) {
            return;
        }
        for (ItemStack stack : stacks) {
            learnStack(stack);
        }
    }

    private void learnStack(ItemStack stack) {
        if (stack == null || stack.isEmpty() || stack.getItem() == null) {
            return;
        }
        KnowledgeClient.learnStack(stack);
    }
}
