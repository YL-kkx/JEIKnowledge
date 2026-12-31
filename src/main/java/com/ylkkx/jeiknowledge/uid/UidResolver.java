package com.ylkkx.jeiknowledge.uid;

import com.ylkkx.jeiknowledge.knowledge.focus.ItemFocusContributors;
import com.ylkkx.jeiknowledge.knowledge.focus.ItemFocusKind;

import net.minecraft.block.Block;
import net.minecraft.enchantment.Enchantment;
import net.minecraft.enchantment.EnchantmentData;
import net.minecraft.init.Items;
import net.minecraft.item.EnumDyeColor;
import net.minecraft.item.Item;
import net.minecraft.item.ItemBanner;
import net.minecraft.item.ItemBucket;
import net.minecraft.item.ItemEnchantedBook;
import net.minecraft.item.ItemMonsterPlacer;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTBase;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.nbt.NBTTagString;
import net.minecraft.potion.PotionEffect;
import net.minecraft.potion.PotionType;
import net.minecraft.potion.PotionUtils;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.fluids.Fluid;
import net.minecraftforge.fluids.FluidRegistry;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.FluidUtil;
import net.minecraftforge.fluids.capability.CapabilityFluidHandler;
import net.minecraftforge.fluids.capability.IFluidHandlerItem;
import net.minecraftforge.fluids.capability.IFluidTankProperties;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

public final class UidResolver {

    public static final String FLUID_PREFIX = ItemFocusKind.FLUID.uidPrefix();

    public static final String ENCHANT_PREFIX = ItemFocusKind.ENCHANTMENT.uidPrefix();

    public static final String ENTITY_PREFIX = ItemFocusKind.ENTITY.uidPrefix();

    public static final int WILDCARD_META = 32767;

    private UidResolver() {
    }

    public static String itemUid(ItemStack stack) {
        ResourceLocation name = registryNameOf(stack);
        if (name == null) {
            return null;
        }
        String base = name.toString();

        if (stack.getMetadata() == WILDCARD_META) {
            return base;
        }

        String subtype = subtypeInfo(stack);
        if (subtype != null) {
            return subtype.isEmpty() ? base : base + ":" + subtype;
        }

        Item item = stack.getItem();
        if (item != null && item.getHasSubtypes()) {
            return base + ":" + stack.getMetadata();
        }

        return base;
    }

    public static boolean hasSubtypeInterpreter(ItemStack stack) {
        if (stack == null || stack.isEmpty()) {
            return false;
        }
        return hasVanillaSubtypeInterpreter(stack.getItem())
                || fluidContainerItemSubtype(stack) != null;
    }

    public static boolean hasVanillaSubtypeInterpreter(Item item) {
        return item == Items.POTIONITEM || item == Items.SPLASH_POTION
                || item == Items.LINGERING_POTION || item == Items.TIPPED_ARROW
                || item == Items.ENCHANTED_BOOK || item == Items.BANNER
                || item == Items.SPAWN_EGG;
    }

    public static String itemWildcardUid(ItemStack stack) {
        ResourceLocation name = registryNameOf(stack);
        return name == null ? null : name.toString();
    }

    public static String uidForItem(Item item) {
        if (item == null || item.getRegistryName() == null) {
            return null;
        }
        return item.getRegistryName().toString();
    }

    public static boolean isSubtypeSensitive(ItemStack stack) {
        if (stack == null || stack.isEmpty()) {
            return false;
        }
        String unique = itemUid(stack);
        String wildcard = itemWildcardUid(stack);
        return unique != null && wildcard != null && !unique.equals(wildcard);
    }

    public static String subtypeInfo(ItemStack stack) {
        if (stack == null || stack.isEmpty()) {
            return null;
        }
        Item item = stack.getItem();
        if (item == Items.POTIONITEM || item == Items.SPLASH_POTION
                || item == Items.LINGERING_POTION || item == Items.TIPPED_ARROW) {
            return potionSubtype(stack);
        }
        if (item == Items.ENCHANTED_BOOK) {
            return enchantedBookSubtype(stack);
        }
        if (item == Items.BANNER) {
            EnumDyeColor color = ItemBanner.getBaseColor(stack);

            return color == null ? "" : color.toString();
        }
        if (item == Items.SPAWN_EGG) {
            ResourceLocation entity = ItemMonsterPlacer.getNamedIdFrom(stack);

            return entity == null ? "" : entity.toString();
        }

        return fluidContainerItemSubtype(stack);
    }

    private static String potionSubtype(ItemStack stack) {
        if (!stack.hasTagCompound()) {

            return "";
        }
        PotionType type = PotionUtils.getPotionFromItem(stack);
        StringBuilder builder = new StringBuilder(type == null ? "" : type.getNamePrefixed(""));
        for (PotionEffect effect : PotionUtils.getEffectsFromStack(stack)) {

            builder.append(';').append(effect);
        }
        return builder.toString();
    }

    private static String enchantedBookSubtype(ItemStack stack) {

        List<String> names = new ArrayList<>();
        NBTTagList stored = ItemEnchantedBook.getEnchantments(stack);
        for (int i = 0; i < stored.tagCount(); i++) {
            NBTTagCompound tag = stored.getCompoundTagAt(i);
            if (tag == null) {
                continue;
            }
            Enchantment enchantment = Enchantment.getEnchantmentByID(tag.getShort("id"));
            if (enchantment == null) {
                continue;
            }
            names.add(enchantment.getName() + ".lvl" + tag.getShort("lvl"));
        }
        Collections.sort(names);
        return names.toString();
    }

    private static ResourceLocation registryNameOf(ItemStack stack) {
        if (stack == null || stack.isEmpty() || stack.getItem() == null) {
            return null;
        }
        return stack.getItem().getRegistryName();
    }

    public static String fluidUid(FluidStack stack) {
        if (stack == null || stack.getFluid() == null) {
            return null;
        }
        String base = FLUID_PREFIX + stack.getFluid().getName();
        NBTTagCompound tag = stack.tag;

        return tag == null ? base : base + tag.toString();
    }

    private static String fluidContainerItemSubtype(ItemStack stack) {
        if (stack == null || stack.isEmpty()) {
            return null;
        }
        try {
            if (!stack.hasCapability(CapabilityFluidHandler.FLUID_HANDLER_ITEM_CAPABILITY, null)) {
                return null;
            }
            IFluidHandlerItem handler =
                    stack.getCapability(CapabilityFluidHandler.FLUID_HANDLER_ITEM_CAPABILITY, null);
            if (handler == null) {
                return null;
            }
            IFluidTankProperties[] tanks = handler.getTankProperties();
            if (tanks == null || tanks.length == 0) {
                return null;
            }
            StringBuilder builder = new StringBuilder();
            for (IFluidTankProperties tank : tanks) {
                FluidStack contents = tank == null ? null : tank.getContents();
                String name = contents == null || contents.getFluid() == null
                        ? null : contents.getFluid().getName();

                builder.append(name == null ? "empty" : name).append(';');
            }
            if (builder.length() == 0) {
                return null;
            }
            if (stack.getHasSubtypes()) {
                builder.append("m=").append(stack.getMetadata());
            }
            return builder.toString();
        } catch (Throwable ignored) {

            return null;
        }
    }

    public static FluidStack fluidOfContainer(ItemStack container) {
        if (container == null || container.isEmpty() || container.getItem() == null) {
            return null;
        }
        Item item = container.getItem();

        if (item == Items.BUCKET) {
            return null;
        }

        if (item == Items.WATER_BUCKET) {
            return new FluidStack(FluidRegistry.WATER, Fluid.BUCKET_VOLUME);
        }
        if (item == Items.LAVA_BUCKET) {
            return new FluidStack(FluidRegistry.LAVA, Fluid.BUCKET_VOLUME);
        }
        if (item == Items.MILK_BUCKET) {
            Fluid milk = FluidRegistry.getFluid("milk");
            return milk == null ? null : new FluidStack(milk, Fluid.BUCKET_VOLUME);
        }

        try {
            FluidStack fluid = FluidUtil.getFluidContained(container);
            if (fluid != null && fluid.getFluid() != null) {
                return fluid;
            }
        } catch (Throwable ignored) {

        }

        if (item instanceof ItemBucket) {
            Block block = bucketContainedBlock((ItemBucket) item);
            Fluid fluid = FluidRegistry.lookupFluidForBlock(block);
            if (fluid != null) {
                return new FluidStack(fluid, Fluid.BUCKET_VOLUME);
            }
        }
        return null;
    }

    private static Block bucketContainedBlock(ItemBucket bucket) {
        for (String fieldName : new String[]{"containedBlock", "field_77876_a"}) {
            try {
                java.lang.reflect.Field field = ItemBucket.class.getDeclaredField(fieldName);
                field.setAccessible(true);
                Object value = field.get(bucket);
                if (value instanceof Block) {
                    return (Block) value;
                }
            } catch (Throwable ignored) {

            }
        }
        for (java.lang.reflect.Field field : ItemBucket.class.getDeclaredFields()) {
            if (field.getType() != Block.class) {
                continue;
            }
            try {
                field.setAccessible(true);
                Object value = field.get(bucket);
                if (value instanceof Block) {
                    return (Block) value;
                }
            } catch (Throwable ignored) {

            }
        }
        return null;
    }

    public static Set<String> containedFluidFocusUids(ItemStack container) {
        Set<String> uids = new LinkedHashSet<>();
        String uid = fluidUid(fluidOfContainer(container));
        if (uid != null) {
            uids.add(uid);
        }
        return uids;
    }

    public static String enchantUid(EnchantmentData data) {
        if (data == null || data.enchantment == null) {
            return null;
        }
        return ENCHANT_PREFIX + data.enchantment.getName() + ".lvl" + data.enchantmentLevel;
    }

    public static Set<String> enchantFocusUids(ItemStack stack) {
        Set<String> uids = new LinkedHashSet<>();
        for (EnchantmentData data : enchantedBookData(stack)) {
            String uid = enchantUid(data);
            if (uid != null) {
                uids.add(uid);
            }
        }
        return uids;
    }

    public static List<EnchantmentData> enchantedBookData(ItemStack stack) {
        List<EnchantmentData> data = new ArrayList<>();
        if (stack == null || stack.isEmpty() || !stack.hasTagCompound()
                || !(stack.getItem() instanceof ItemEnchantedBook)) {
            return data;
        }
        try {
            NBTTagList stored = ItemEnchantedBook.getEnchantments(stack);
            if (stored == null) {
                return data;
            }
            for (int i = 0; i < stored.tagCount(); i++) {
                NBTTagCompound tag = stored.getCompoundTagAt(i);
                Enchantment enchantment = enchantmentFromTag(tag);
                if (enchantment == null) {
                    continue;
                }

                int level = tag.getShort("lvl");
                data.add(new EnchantmentData(enchantment, level));
            }
        } catch (Throwable ignored) {

        }
        return data;
    }

    public static Enchantment enchantmentFromTag(NBTTagCompound tag) {
        if (tag == null || !tag.hasKey("id")) {
            return null;
        }
        try {
            NBTBase idTag = tag.getTag("id");
            if (idTag instanceof NBTTagString) {
                String location = ((NBTTagString) idTag).getString();
                if (location == null || location.isEmpty()) {
                    return null;
                }
                Enchantment byLocation = Enchantment.getEnchantmentByLocation(location);
                if (byLocation != null) {
                    return byLocation;
                }

                if (!location.contains(":")) {
                    return Enchantment.getEnchantmentByLocation("minecraft:" + location);
                }
                return null;
            }
            return Enchantment.getEnchantmentByID(tag.getShort("id"));
        } catch (Throwable ignored) {
            return null;
        }
    }

    public static Set<String> extraFocusUids(ItemStack stack) {
        if (stack == null || stack.isEmpty()) {
            return new LinkedHashSet<>();
        }
        return ItemFocusContributors.fallbackUids(stack);
    }

    public static Set<String> focusUids(ItemStack stack) {
        if (stack == null || stack.isEmpty()) {
            return Collections.emptySet();
        }
        Set<String> uids = new LinkedHashSet<>();
        String unique = itemUid(stack);
        if (unique != null) {
            uids.add(unique);
        }
        uids.addAll(extraFocusUids(stack));
        return uids;
    }

    public static Set<String> focusUids(Iterable<ItemStack> stacks) {
        Set<String> all = new LinkedHashSet<>();
        if (stacks == null) {
            return all;
        }
        for (ItemStack stack : stacks) {
            all.addAll(focusUids(stack));
        }
        return all;
    }

    public static String entityUid(ResourceLocation entityId) {
        if (entityId == null) {
            return null;
        }
        return ENTITY_PREFIX + entityId;
    }

    public static boolean isAuxiliaryUid(String uid) {
        if (uid == null || uid.isEmpty()) {
            return false;
        }
        for (ItemFocusKind kind : ItemFocusKind.values()) {
            if (kind.matches(uid)) {
                return true;
            }
        }
        return false;
    }

    public static boolean isItemUid(String uid) {
        return uid != null && !isAuxiliaryUid(uid);
    }

    public static Set<String> empty() {
        return Collections.emptySet();
    }
}
