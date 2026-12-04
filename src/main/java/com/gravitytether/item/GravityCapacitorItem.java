package com.gravitytether.item;

import java.util.List;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;

public final class GravityCapacitorItem extends GravityEnergyItem {
    public static final int CAPACITY = 50_000;
    private static final int TRANSFER_PER_TICK = 25;
    private static final String ENABLED = "GravityCapacitorEnabled";

    public GravityCapacitorItem(Properties properties) {
        super(properties);
    }

    private static boolean enabled(ItemStack stack) {
        return stack.hasTag() && stack.getTag().getBoolean(ENABLED);
    }

    private static Component status(ItemStack stack) {
        return Component.translatable(enabled(stack) ? "message.gravitytether.capacitor.on"
                : "message.gravitytether.capacitor.off");
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (!player.isShiftKeyDown()) return InteractionResultHolder.pass(stack);
        if (!player.isAlive() || player.isSpectator()) return InteractionResultHolder.fail(stack);
        if (!level.isClientSide) {
            stack.getOrCreateTag().putBoolean(ENABLED, !enabled(stack));
            player.displayClientMessage(status(stack), true);
        }
        player.startUsingItem(hand);
        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
    }

    @Override
    public int getUseDuration(ItemStack stack) {
        return 72_000;
    }

    @Override
    public void inventoryTick(ItemStack stack, Level level, Entity entity, int slot, boolean selected) {
        if (level.isClientSide || !(entity instanceof Player player) || !player.isAlive()
                || player.isSpectator() || !enabled(stack)) return;
        int remaining = Math.min(TRANSFER_PER_TICK, GravityEnergy.get(stack));
        if (remaining == 0) return;
        remaining -= recharge(stack, player.getMainHandItem(), remaining);
        var inventory = player.getInventory();
        for (int targetSlot = 0; targetSlot < inventory.getContainerSize() && remaining > 0; targetSlot++) {
            ItemStack target = inventory.getItem(targetSlot);
            if (target != player.getMainHandItem()) remaining -= recharge(stack, target, remaining);
        }
    }

    private static int recharge(ItemStack source, ItemStack target, int limit) {
        if (target.getItem() instanceof GravityCapacitorItem || target.getItem() instanceof RecallBeaconItem) return 0;
        return GravityEnergy.transfer(source, target, limit);
    }

    @Override
    public void appendHoverText(ItemStack stack, Level level, List<Component> tooltip, TooltipFlag flag) {
        super.appendHoverText(stack, level, tooltip, flag);
        tooltip.add(status(stack));
    }
}
