package com.gravitytether.item;

import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

public final class RecallBeaconItem extends GravityEnergyItem {
    private static final String POINT = "RecallPoint";
    private static final DustParticleOptions DUST = new DustParticleOptions(new Vector3f(0.05F, 0.9F, 0.8F), 1);

    public RecallBeaconItem(Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (!(player instanceof ServerPlayer serverPlayer)) {
            return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
        }
        ServerLevel source = serverPlayer.serverLevel();
        Vec3 origin = player.position();
        if (player.isShiftKeyDown()) {
            CompoundTag point = stack.getOrCreateTagElement(POINT);
            point.putString("Dimension", source.dimension().location().toString());
            point.putDouble("X", origin.x);
            point.putDouble("Y", origin.y);
            point.putDouble("Z", origin.z);
            trail(source, origin, origin.add(0, 2, 0));
            return InteractionResultHolder.success(stack);
        }
        CompoundTag point = stack.getTagElement(POINT);
        if (point == null || player.getCooldowns().isOnCooldown(this)
                || !GravityEnergy.canSpend(player, stack, 500)) return InteractionResultHolder.fail(stack);
        ResourceLocation id = ResourceLocation.tryParse(point.getString("Dimension"));
        Vec3 target = position(point);
        if (id == null || target == null) return InteractionResultHolder.fail(stack);
        ServerLevel destination = source.getServer().getLevel(ResourceKey.create(Registries.DIMENSION, id));
        if (destination == null
                || !destination.getWorldBorder().isWithinBounds(player.getBoundingBox().move(target.subtract(origin)))) {
            return InteractionResultHolder.fail(stack);
        }
        destination.getChunkAt(net.minecraft.core.BlockPos.containing(target));
        if (target.y < destination.getMinBuildHeight() || target.y + player.getBbHeight() > destination.getMaxBuildHeight()
                || !destination.noCollision(player, player.getBoundingBox().move(target.subtract(origin)))) {
            return InteractionResultHolder.fail(stack);
        }
        serverPlayer.stopRiding();
        serverPlayer.teleportTo(destination, target.x, target.y, target.z, player.getYRot(), player.getXRot());
        GravityEnergy.spend(player, stack, 500);
        player.setDeltaMovement(Vec3.ZERO);
        player.hurtMarked = true;
        player.fallDistance = 0;
        player.getCooldowns().addCooldown(this, 100);

        Vec3 departure = origin.add(0, 0.8, 0);
        Vec3 arrival = target.add(0, 0.8, 0);
        if (source == destination) {
            Vec3 path = arrival.subtract(departure);
            Vec3 step = path.normalize().scale(Math.min(24, path.length() / 2));
            trail(source, departure, departure.add(step));
            trail(destination, arrival.subtract(step), arrival);
        } else {
            trail(source, departure, departure.add(0, 2, 0));
            trail(destination, arrival.add(0, 2, 0), arrival);
        }
        return InteractionResultHolder.success(stack);
    }

    @Override
    public void inventoryTick(ItemStack stack, Level level, Entity entity, int slot, boolean selected) {
        if (!(level instanceof ServerLevel serverLevel) || !(entity instanceof ServerPlayer player)
                || level.getGameTime() % 10 != 0) return;
        CompoundTag point = stack.getTagElement(POINT);
        if (point == null || !level.dimension().location().toString().equals(point.getString("Dimension"))) return;
        Vec3 target = position(point);
        if (target != null && player.distanceToSqr(target) < 64 * 64) {
            trail(serverLevel, target.add(0, 0.2, 0), target.add(0, 1.7, 0));
        }
    }

    private static Vec3 position(CompoundTag point) {
        if (!point.contains("X", Tag.TAG_DOUBLE) || !point.contains("Y", Tag.TAG_DOUBLE)
                || !point.contains("Z", Tag.TAG_DOUBLE)) return null;
        Vec3 target = new Vec3(point.getDouble("X"), point.getDouble("Y"), point.getDouble("Z"));
        return Double.isFinite(target.x) && Double.isFinite(target.y) && Double.isFinite(target.z) ? target : null;
    }

    private static void trail(ServerLevel level, Vec3 start, Vec3 end) {
        int steps = Math.max(1, (int) Math.ceil(start.distanceTo(end) * 2));
        for (int i = 0; i <= steps; i++) {
            Vec3 point = start.lerp(end, (double) i / steps);
            level.sendParticles(DUST, point.x, point.y, point.z, 1, 0.07, 0.07, 0.07, 0);
        }
    }
}
