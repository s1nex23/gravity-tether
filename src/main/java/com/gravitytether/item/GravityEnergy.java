package com.gravitytether.item;

import com.gravitytether.mechanic.GravityArmor;
import net.minecraft.ChatFormatting;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

public final class GravityEnergy {
    public static final int CAPACITY = 10_000;
    static final int COLOR = 0x24E6D0;
    private static final String KEY = "GravityEnergy";

    private GravityEnergy() {}

    public static int capacity(ItemStack stack) {
        return stack.getItem() instanceof GravityCapacitorItem ? GravityCapacitorItem.CAPACITY : CAPACITY;
    }

    public static int get(ItemStack stack) {
        CompoundTag tag = stack.getTag();
        int capacity = capacity(stack);
        return tag == null || !tag.contains(KEY, Tag.TAG_ANY_NUMERIC)
                ? (stack.getItem() instanceof GravityCapacitorItem ? 0 : capacity)
                : Mth.clamp(tag.getInt(KEY), 0, capacity);
    }

    static void set(ItemStack stack, int amount) {
        stack.getOrCreateTag().putInt(KEY, Mth.clamp(amount, 0, capacity(stack)));
    }

    static boolean isChargeable(ItemStack stack) {
        return !stack.isEmpty() && (stack.getItem() instanceof GravityEnergyItem
                || stack.getItem() instanceof GravitySwordItem || stack.getItem() instanceof GravityPickaxeItem
                || stack.getItem() instanceof GravityArmorItem);
    }

    public static int transfer(ItemStack source, ItemStack target, int limit) {
        if (source == target || limit <= 0 || !isChargeable(source) || !isChargeable(target)) return 0;
        int available = get(source);
        int charge = get(target);
        int amount = Math.min(limit, Math.min(available, capacity(target) - charge));
        if (amount > 0) {
            set(source, available - amount);
            set(target, charge + amount);
        }
        return amount;
    }

    public static boolean canSpend(Player player, ItemStack stack, int amount) {
        return player.isCreative() || get(stack) >= cost(player, amount);
    }

    public static boolean spend(Player player, ItemStack stack, int amount) {
        if (!canSpend(player, stack, amount)) return false;
        if (!player.isCreative()) set(stack, get(stack) - cost(player, amount));
        return true;
    }

    private static int cost(Player player, int amount) {
        return GravityArmor.hasFullSet(player) ? (amount * 7 + 5) / 10 : amount;
    }

    static int barWidth(ItemStack stack) {
        return Math.round(13F * get(stack) / capacity(stack));
    }

    static Component tooltip(ItemStack stack) {
        return Component.translatable("tooltip.gravitytether.energy", get(stack), capacity(stack))
                .withStyle(ChatFormatting.AQUA);
    }
}

