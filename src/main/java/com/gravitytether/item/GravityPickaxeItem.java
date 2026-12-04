package com.gravitytether.item;

import com.gravitytether.registry.ModContent;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.*;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;

public final class GravityPickaxeItem extends PickaxeItem {
    private static final String AREA = "GravityAreaMining";
    private static final int COST = 25;
    private static final Set<ServerPlayer> AREA_MINERS = new HashSet<>();

    public GravityPickaxeItem(Properties properties) {
        super(Tiers.NETHERITE, 1, -2.8F, properties);
    }

    @Override
    public float getDestroySpeed(ItemStack stack, BlockState state) {
        return state.is(BlockTags.MINEABLE_WITH_SHOVEL) ? Tiers.NETHERITE.getSpeed()
                : super.getDestroySpeed(stack, state);
    }

    @Override
    public boolean isCorrectToolForDrops(BlockState state) {
        return state.is(BlockTags.MINEABLE_WITH_SHOVEL) || super.isCorrectToolForDrops(state);
    }

    public static void initialize() {
        PlayerBlockBreakEvents.BEFORE.register((level, player, pos, state, blockEntity) -> {
            ItemStack stack = player.getMainHandItem();
            return !areaMode(stack) || !stack.isCorrectToolForDrops(state) || GravityEnergy.canSpend(player, stack, COST);
        });
        PlayerBlockBreakEvents.AFTER.register((level, player, pos, state, blockEntity) -> {
            if (!(player instanceof ServerPlayer miner)) return;
            ItemStack stack = miner.getMainHandItem();
            if (!areaMode(stack) || !stack.isCorrectToolForDrops(state)
                    || !GravityEnergy.spend(miner, stack, COST) || !AREA_MINERS.add(miner)) return;
            try {
                mineNeighbors(miner, pos, stack);
            } finally {
                AREA_MINERS.remove(miner);
            }
        });
    }

    private static boolean areaMode(ItemStack stack) {
        return stack.is(ModContent.GRAVITY_PICKAXE) && stack.hasTag() && stack.getTag().getBoolean(AREA);
    }

    private static void mineNeighbors(ServerPlayer player, BlockPos center, ItemStack stack) {
        Level level = player.level();
        var look = player.getLookAngle();
        var eye = player.getEyePosition();
        var hit = new net.minecraft.world.phys.AABB(center).clip(eye, eye.add(look.scale(6)));
        var offset = hit.orElseGet(() -> eye.subtract(look)).subtract(net.minecraft.world.phys.Vec3.atCenterOf(center));
        Direction.Axis axis = Direction.getNearest(offset.x, offset.y, offset.z).getAxis();
        for (int first = -1; first <= 1; first++) {
            for (int second = -1; second <= 1; second++) {
                if (first == 0 && second == 0) continue;
                if (player.getMainHandItem() != stack || !GravityEnergy.canSpend(player, stack, COST)) return;
                BlockPos pos = switch (axis) {
                    case X -> center.offset(0, first, second);
                    case Y -> center.offset(first, 0, second);
                    case Z -> center.offset(first, second, 0);
                };
                if (!level.hasChunkAt(pos) || !level.mayInteract(player, pos)) continue;
                var state = level.getBlockState(pos);
                if (!state.isAir() && stack.isCorrectToolForDrops(state) && state.getDestroySpeed(level, pos) >= 0) {
                    player.gameMode.destroyBlock(pos);
                }
            }
        }
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (!player.isShiftKeyDown()) return InteractionResultHolder.pass(stack);
        if (!level.isClientSide) {
            boolean area = !areaMode(stack);
            stack.getOrCreateTag().putBoolean(AREA, area);
            player.displayClientMessage(mode(area), true);
        }
        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
    }

    private static Component mode(boolean area) {
        return Component.translatable("tooltip.gravitytether.gravity_pickaxe.mode", area ? "3\u00d73" : "1\u00d71");
    }

    @Override
    public void inventoryTick(ItemStack stack, Level level, Entity entity, int slot, boolean selected) {
        if (!selected || level.isClientSide || !(entity instanceof Player player) || player.isSpectator()) return;
        for (ItemEntity item : level.getEntitiesOfClass(ItemEntity.class, player.getBoundingBox().inflate(5),
                drop -> drop.distanceToSqr(player) <= 25 && !drop.hasPickUpDelay())) {
            var toward = player.position().add(0, 0.35, 0).subtract(item.position());
            item.setDeltaMovement(toward.normalize().scale(Math.min(0.65, toward.length())));
            item.hurtMarked = true;
        }
    }

    @Override public boolean isBarVisible(ItemStack stack) { return true; }
    @Override public int getBarWidth(ItemStack stack) { return GravityEnergy.barWidth(stack); }
    @Override public int getBarColor(ItemStack stack) { return GravityEnergy.COLOR; }

    @Override
    public void appendHoverText(ItemStack stack, Level level, List<Component> tooltip, TooltipFlag flag) {
        GravityTooltips.append(stack, tooltip);
        tooltip.add(GravityEnergy.tooltip(stack));
        tooltip.add(mode(areaMode(stack)));
    }
}
