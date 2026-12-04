package com.gravitytether.mechanic;

import com.gravitytether.GravityTether;
import com.gravitytether.item.GravityEnergy;
import net.minecraft.world.item.ItemStack;
import com.gravitytether.registry.ModContent;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Set;
import java.util.Map;
import java.util.UUID;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerWorldEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.PacketByteBufs;
import net.minecraft.network.protocol.game.ClientboundTeleportEntityPacket;
import net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.FallingBlockEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;

public final class GravityGun {
    public static final ResourceLocation CHANNEL = GravityTether.id("gravity_gun_input");
    public static final ResourceLocation HELD_BLOCK = GravityTether.id("gravity_gun_held_block");
    public static final double HOLD_DISTANCE = 3.5;
    private static final double REACH = 10;
    private static final Map<ServerLevel, State> STATES = new HashMap<>();

    private GravityGun() {}

    public static void initialize() {
        ServerPlayNetworking.registerGlobalReceiver(CHANNEL, (server, player, handler, buffer, sender) -> {
            boolean use = buffer.readBoolean();
            boolean fire = buffer.readBoolean();
            server.execute(() -> input(player, use, fire));
        });
        ServerTickEvents.END_WORLD_TICK.register(GravityGun::tick);
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> STATES.values().removeIf(state -> {
            Hold hold = state.held.remove(handler.player.getUUID());
            if (hold != null) hold.release();
            state.blocks.values().removeIf(shot -> shot.owner == handler.player);
            state.launched.values().removeIf(shot -> shot.owner == handler.player);
            return state.isEmpty();
        }));
        ServerWorldEvents.UNLOAD.register((server, level) -> {
            State state = STATES.remove(level);
            if (state != null) state.held.values().forEach(Hold::release);
        });
    }

    private static boolean equipped(ServerPlayer player) {
        return player.isAlive() && !player.isSpectator() && player.getMainHandItem().is(ModContent.GRAVITY_GUN);
    }

    private static void input(ServerPlayer player, boolean use, boolean fire) {
        ServerLevel level = player.serverLevel();
        if (!equipped(player)) return;
        State state = STATES.computeIfAbsent(level, ignored -> new State());
        UUID owner = player.getUUID();
        Hold hold = state.held.get(owner);
        if (hold != null && !valid(player, hold, level)) {
            hold.release();
            state.held.remove(owner);
            if (hold.entity instanceof FallingBlockEntity) sendHeldBlock(player, null);
            hold = null;
        }
        if (hold != null && (fire || !use)) {
            hold.release();
            state.held.remove(owner);
            if (hold.entity instanceof FallingBlockEntity) sendHeldBlock(player, null);
            if (fire && GravityEnergy.spend(player, player.getMainHandItem(), 200)) {
                Vec3 velocity = player.getLookAngle().scale(4);
                hold.entity.setDeltaMovement(velocity);
                hold.entity.hurtMarked = true;
                Shot shot = new Shot(player, hold.entity.position(), level.getGameTime() + 40);
                if (hold.entity instanceof Mob mob) {
                    state.launched.put(mob, shot);
                } else if (hold.entity instanceof FallingBlockEntity block) {
                    block.setDeltaMovement(player.getLookAngle().scale(3.8));
                    state.blocks.put(block, shot);
                }
            }
            return;
        }
        if (!use || fire) return;
        if (hold != null) {
            hold.expires = level.getGameTime() + 5;
            return;
        }
        Vec3 eye = player.getEyePosition();
        Vec3 ray = player.getLookAngle().scale(REACH);
        Vec3 end = clip(level, player, eye, eye.add(ray));
        EntityHitResult hit = ProjectileUtil.getEntityHitResult(player, eye, end,
                player.getBoundingBox().expandTowards(ray).inflate(1),
                entity -> entity instanceof Mob mob && mob.isAlive() && mob.isPickable(),
                eye.distanceToSqr(end));
        if (hit != null && hit.getEntity() instanceof Mob mob && !mob.isPassenger() && !mob.isVehicle()
                && !state.launched.containsKey(mob)
                && state.held.values().stream().noneMatch(other -> other.entity == mob)
                && GravityEnergy.spend(player, player.getMainHandItem(), 200)) {
            state.held.put(owner, new Hold(mob, player.getMainHandItem(), level.getGameTime() + 5));
        } else if (hit == null) {
            grabBlock(level, player, state, eye);
        }
    }

    private static void grabBlock(ServerLevel level, ServerPlayer player, State state, Vec3 eye) {
        BlockHitResult hit = level.clip(new ClipContext(eye, eye.add(player.getLookAngle().scale(8)),
                ClipContext.Block.OUTLINE, ClipContext.Fluid.ANY, player));
        var pos = hit.getBlockPos();
        if (hit.getType() != HitResult.Type.BLOCK || !level.mayInteract(player, pos)
                || !player.mayBuild()) return;
        var block = level.getBlockState(pos);
        if (block.isAir() || block.is(Blocks.BEDROCK) || block.is(Blocks.NETHER_PORTAL)
                || block.is(Blocks.END_PORTAL) || block.is(Blocks.END_GATEWAY)
                || !block.getFluidState().isEmpty() || block.hasBlockEntity()
                || block.getDestroySpeed(level, pos) < 0 || !block.blocksMotion()
                || !GravityEnergy.spend(player, player.getMainHandItem(), 200)) return;
        FallingBlockEntity entity = FallingBlockEntity.fall(level, pos, block);
        state.held.put(player.getUUID(), new Hold(entity, player.getMainHandItem(), level.getGameTime() + 5));
        sendHeldBlock(player, entity);
    }

    private static void sendHeldBlock(ServerPlayer player, FallingBlockEntity block) {
        if (!ServerPlayNetworking.canSend(player, HELD_BLOCK)) return;
        var buffer = PacketByteBufs.create();
        buffer.writeVarInt(block == null ? -1 : block.getId());
        ServerPlayNetworking.send(player, HELD_BLOCK, buffer);
    }

    private static Vec3 clip(ServerLevel level, LivingEntity source, Vec3 start, Vec3 end) {
        return level.clip(new ClipContext(start, end, ClipContext.Block.COLLIDER,
                ClipContext.Fluid.NONE, source)).getLocation();
    }

    private static boolean valid(ServerPlayer player, Hold hold, ServerLevel level) {
        return equipped(player) && player.getMainHandItem() == hold.tool
                && hold.entity.isAlive() && hold.entity.level() == level
                && player.distanceToSqr(hold.entity) <= REACH * REACH && hold.expires >= level.getGameTime();
    }

    private static void tick(ServerLevel level) {
        State state = STATES.get(level);
        if (state == null) return;
        state.held.entrySet().removeIf(entry -> {
            Hold hold = entry.getValue();
            ServerPlayer player = level.getServer().getPlayerList().getPlayer(entry.getKey());
            if (player == null || player.level() != level || !valid(player, hold, level)) {
                hold.release();
                if (player != null && player.level() == level && hold.entity instanceof FallingBlockEntity) {
                    sendHeldBlock(player, null);
                }
                return true;
            }
            Vec3 eye = player.getEyePosition();
            Vec3 center = clip(level, player, eye, eye.add(player.getLookAngle().scale(HOLD_DISTANCE)));
            Vec3 feet = center.add(0, -hold.entity.getBbHeight() / 2, 0);
            if (hold.entity instanceof FallingBlockEntity block) {
                block.time = 0;
                block.setDeltaMovement(Vec3.ZERO);
                block.move(MoverType.SELF, feet.subtract(block.position()));
                block.setOnGround(false);
                level.getChunkSource().broadcast(block, new ClientboundTeleportEntityPacket(block));
                level.getChunkSource().broadcast(block, new ClientboundSetEntityMotionPacket(block));
            } else {
                hold.entity.setDeltaMovement(GravityMechanics.limit(feet.subtract(hold.entity.position()), 1.6));
                hold.entity.hurtMarked = true;
            }
            hold.entity.fallDistance = 0;
            return false;
        });
        state.blocks.entrySet().removeIf(entry -> blockImpact(level, entry.getKey(), entry.getValue()));
        state.launched.entrySet().removeIf(entry -> impact(level, entry.getKey(), entry.getValue()));
        if (state.isEmpty()) STATES.remove(level);
    }

    private static boolean blockImpact(ServerLevel level, FallingBlockEntity block, Shot shot) {
        if (block.level() != level || block.isRemoved() && block.getRemovalReason() != Entity.RemovalReason.DISCARDED) {
            return true;
        }
        if (level.getGameTime() == shot.expires - 40) return false;
        Vec3 travel = block.position().subtract(shot.previous);
        Vec3 offset = new Vec3(0, block.getBbHeight() / 2, 0);
        Vec3 start = shot.previous.add(offset);
        Vec3 end = block.position().add(offset);
        double radius = block.getBbWidth() / 2;
        for (Mob mob : level.getEntitiesOfClass(Mob.class,
                block.getBoundingBox().expandTowards(travel.reverse()), Mob::isAlive)) {
            var bounds = mob.getBoundingBox().inflate(radius);
            if ((bounds.contains(start) || bounds.clip(start, end).isPresent()) && shot.hit.add(mob.getUUID())) {
                mob.hurt(level.damageSources().mobProjectile(block, shot.owner), 10);
            }
        }
        shot.previous = block.position();
        return block.isRemoved() || block.onGround() || level.getGameTime() >= shot.expires;
    }

    private static boolean impact(ServerLevel level, Mob mob, Shot shot) {
        if (!mob.isAlive() || mob.level() != level || level.getGameTime() >= shot.expires) return true;
        if (level.getGameTime() == shot.expires - 40) return false;
        Vec3 travel = mob.position().subtract(shot.previous);
        Vec3 center = mob.position().add(0, mob.getBbHeight() / 2, 0);
        EntityHitResult hit = ProjectileUtil.getEntityHitResult(level, mob, center.subtract(travel), center,
                mob.getBoundingBox().expandTowards(travel.reverse()).inflate(0.5),
                entity -> entity instanceof Mob other && other.isAlive() && other.isPickable(),
                mob.getBbWidth() / 2);
        if (hit != null || mob.horizontalCollision || mob.verticalCollision) {
            var damage = level.damageSources().mobProjectile(mob, shot.owner);
            if (hit != null) hit.getEntity().hurt(damage, 18);
            mob.hurt(damage, 18);
            mob.setDeltaMovement(Vec3.ZERO);
            mob.hurtMarked = true;
            return true;
        }
        shot.previous = mob.position();
        return false;
    }

    private static final class State {
        final Map<UUID, Hold> held = new HashMap<>();
        final Map<Mob, Shot> launched = new HashMap<>();
        final Map<FallingBlockEntity, Shot> blocks = new HashMap<>();

        boolean isEmpty() {
            return held.isEmpty() && launched.isEmpty() && blocks.isEmpty();
        }
    }

    private static final class Hold {
        final Entity entity;
        final boolean noGravity;
        long expires;

        final ItemStack tool;

        Hold(Entity entity, ItemStack tool, long expires) {
            this.tool = tool;
            this.entity = entity;
            this.noGravity = entity.isNoGravity();
            this.expires = expires;
            entity.setNoGravity(true);
            entity.setDeltaMovement(Vec3.ZERO);
        }

        void release() {
            entity.setNoGravity(noGravity);
            entity.setDeltaMovement(Vec3.ZERO);
            entity.hurtMarked = true;
        }
    }

    private static final class Shot {
        final ServerPlayer owner;
        final long expires;
        Vec3 previous;
        final Set<UUID> hit = new HashSet<>();

        Shot(ServerPlayer owner, Vec3 previous, long expires) {
            this.owner = owner;
            this.previous = previous;
            this.expires = expires;
        }
    }
}
