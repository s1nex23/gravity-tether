package com.gravitytether.mechanic;

import com.gravitytether.GravityTether;
import com.gravitytether.entity.GravityProjectiles;
import com.gravitytether.item.GravityHarpoonItem;
import com.gravitytether.item.RecallBeaconItem;
import com.gravitytether.network.EffectSync;
import com.gravitytether.registry.ModContent;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.WeakHashMap;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerWorldEvents;
import com.gravitytether.item.GravityWellBlock;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.fabricmc.fabric.api.networking.v1.PacketByteBufs;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

public final class GravityMechanics {
    public static final ResourceLocation HARPOON_PULL = GravityTether.id("harpoon_pull");
    public static final ResourceLocation HARPOON_RELEASE = GravityTether.id("harpoon_release");
    private static final double HARPOON_RANGE = 48;
    private static final double ARRIVAL_DISTANCE = 1.8;
    private static final int SYNC_PERIOD = 4;
    private static final Map<ServerLevel, WorldEffects> WORLDS = new WeakHashMap<>();

    private GravityMechanics() {}

    public interface PullState {
        void gravitytether$refreshPull(Vec3 point);
        Vec3 gravitytether$pullPoint();
        boolean gravitytether$isPulling();
    }

    public static boolean isHarpoonPulling(Player player) {
        return ((PullState) player).gravitytether$isPulling();
    }

    public static void initialize() {
        GravityProjectiles.initialize();
        ServerPlayNetworking.registerGlobalReceiver(HARPOON_RELEASE, (server, player, handler, buffer, sender) ->
                server.execute(() -> releaseHarpoon(player)));
        RepulsorDash.initialize();
        GravityGun.initialize();
        UseBlockCallback.EVENT.register((player, world, hand, hit) -> {
            if (!player.isSpectator() && player.isShiftKeyDown()) {
                var state = world.getBlockState(hit.getBlockPos());
                if (state.getBlock() instanceof GravityWellBlock well) {
                    return well.activate(state, world, hit.getBlockPos(), player);
                }
            }
            if (!player.isSpectator() && player.getItemInHand(hand).getItem() instanceof GravityHarpoonItem harpoon) {
                return harpoon.use(world, player, hand).getResult();
            }
            if (!player.isSpectator() && player.getItemInHand(hand).getItem() instanceof RecallBeaconItem beacon) {
                return beacon.use(world, player, hand).getResult();
            }
            return InteractionResult.PASS;
        });
        ServerTickEvents.END_WORLD_TICK.register(GravityMechanics::tick);
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> {
            ServerPlayer player = handler.player;
            ServerLevel world = player.serverLevel();
            UUID owner = player.getUUID();
            TetherManager.removePlayer(world, owner);
            WorldEffects effects = WORLDS.get(world);
            if (effects != null) {
                effects.pulls.remove(owner);
                effects.fallProtection.remove(owner);
            }
        });
        ServerWorldEvents.UNLOAD.register((server, world) -> {
            TetherManager.unload(world);
            GravityWellManager.unload(world);
            WORLDS.remove(world);
        });
        ServerLivingEntityEvents.AFTER_DEATH.register(GravityWellManager::creditFallDeath);
        ServerLivingEntityEvents.ALLOW_DAMAGE.register((entity, source, amount) -> {
            if (entity instanceof net.minecraft.world.entity.player.Player wearer && source.is(DamageTypeTags.IS_FALL)
                    && RepulsorDash.hasBoots(wearer)) return false;
            if (entity instanceof ServerPlayer player && source.is(DamageTypeTags.IS_FALL)) {
                WorldEffects effects = WORLDS.get(player.serverLevel());
                if (effects != null) {
                    FallProtection protection = effects.fallProtection.remove(player.getUUID());
                    return protection == null || protection.expiresAt <= player.serverLevel().getGameTime();
                }
            }
            return true;
        });
    }

    public static void hit(ServerPlayer player, TetherAnchor anchor, boolean linkMode) {
        hit(player, anchor, linkMode, InteractionHand.MAIN_HAND);
    }

    public static void hit(ServerPlayer player, TetherAnchor anchor, boolean linkMode, InteractionHand hand) {
        ServerLevel world = player.serverLevel();
        Vec3 point = anchor.resolve(world);
        if (point == null) {
            return;
        }
        world.playSound(null, point.x, point.y, point.z, ModContent.HARPOON_HIT,
                SoundSource.PLAYERS, 0.7F, 1.2F);
        if (linkMode) {
            TetherManager.hit(player, anchor);
            return;
        }

        Vec3 origin = player.getEyePosition();
        HumanoidArm arm = hand == InteractionHand.MAIN_HAND ? player.getMainArm() : player.getMainArm().getOpposite();
        UUID beamId = UUID.randomUUID();
        LivingEntity target = anchor.living(world);
        if (target != null) {
            target.setDeltaMovement(origin.subtract(point).normalize().scale(2.0).add(0, 0.35, 0));
            target.hurtMarked = true;
        } else if (origin.distanceToSqr(point) <= HARPOON_RANGE * HARPOON_RANGE
                && applyHarpoonPull(player, point, effects(world), world.getGameTime())) {
            effects(world).pulls.put(player.getUUID(), new ActivePull(anchor, beamId, arm));
            var advancement = world.getServer().getAdvancements().getAdvancement(
                    com.gravitytether.GravityTether.id("first_flight"));
            if (advancement != null) player.getAdvancements().award(advancement, "launch");
            return;
        }
        effects(world).strikes.add(new Strike(shotBeam(player, point, beamId, arm), world.getGameTime() + 10));
    }

    private static EffectSync.Beam shotBeam(ServerPlayer player, Vec3 point, UUID id, HumanoidArm arm) {
        return new EffectSync.Beam(id, player.getEyePosition(), point, EffectSync.SHOT, player.getId(), arm);
    }

    static Vec3 limit(Vec3 vector, double maximum) {
        double squared = vector.lengthSqr();
        return squared > maximum * maximum ? vector.scale(maximum / Math.sqrt(squared)) : vector;
    }

    static void pull(Entity body, Vec3 direction, double force, double limit) {
        if (direction.lengthSqr() > 0.000001) {
            accelerate(body, direction.normalize().scale(force), limit);
        }
    }

    static void accelerate(Entity body, Vec3 acceleration, double maxSpeed) {
        Vec3 previous = body.getDeltaMovement();
        Vec3 next = limit(previous.add(acceleration), Math.max(maxSpeed, previous.length()));
        body.setDeltaMovement(next);
        if (next.distanceToSqr(previous) > 0.00001) {
            body.hurtMarked = true;
        }
    }

    private static WorldEffects effects(ServerLevel world) {
        return WORLDS.computeIfAbsent(world, ignored -> new WorldEffects());
    }

    public static boolean applyHarpoonMotion(Player player, Vec3 point) {
        Vec3 toward = point.subtract(player.getEyePosition());
        if (toward.lengthSqr() < ARRIVAL_DISTANCE * ARRIVAL_DISTANCE) return false;
        player.setDeltaMovement(toward.normalize().scale(1.25));
        player.fallDistance = 0;
        return true;
    }

    public static Vec3 slingshotVelocity(Player player, Vec3 point) {
        return point.subtract(player.getEyePosition()).normalize().scale(1.55).add(0, 0.45, 0);
    }

    private static boolean applyHarpoonPull(ServerPlayer player, Vec3 point, WorldEffects effects, long now) {
        if (!applyHarpoonMotion(player, point)) {
            finishPull(player, player.getDeltaMovement().multiply(0.35, 0, 0.35).add(0, 0.32, 0));
            return false;
        }
        syncPull(player, point);
        effects.fallProtection.put(player.getUUID(), new FallProtection(now + 2, now + 160));
        return true;
    }

    private static void releaseHarpoon(ServerPlayer player) {
        if (!player.isAlive()) return;
        WorldEffects effects = WORLDS.get(player.serverLevel());
        ActivePull pull = effects == null ? null : effects.pulls.remove(player.getUUID());
        if (pull == null) return;
        Vec3 point = pull.anchor.resolve(player.serverLevel());
        finishPull(player, point == null ? null : slingshotVelocity(player, point));
    }

    private static void finishPull(ServerPlayer player, Vec3 launch) {
        syncPull(player, null);
        if (launch != null) {
            player.setDeltaMovement(launch);
            player.fallDistance = 0;
            player.hurtMarked = true;
        }
    }

    private static void syncPull(ServerPlayer player, Vec3 point) {
        ((PullState) player).gravitytether$refreshPull(point);
        if (player.connection != null && ServerPlayNetworking.canSend(player, HARPOON_PULL)) {
            var buffer = PacketByteBufs.create();
            buffer.writeBoolean(point != null);
            if (point != null) buffer.writeDouble(point.x).writeDouble(point.y).writeDouble(point.z);
            ServerPlayNetworking.send(player, HARPOON_PULL, buffer);
        }
    }

    private static void tick(ServerLevel world) {
        TetherManager tethers = TetherManager.of(world);
        GravityWellManager wells = GravityWellManager.of(world);
        tethers.tick(world);
        wells.tick(world);
        WorldEffects effects = effects(world);
        long now = world.getGameTime();
        effects.pulls.entrySet().removeIf(entry -> {
            ActivePull pull = entry.getValue();
            if (!(world.getEntity(entry.getKey()) instanceof ServerPlayer player)
                    || !player.isAlive()) return true;
            Vec3 point = pull.anchor.resolve(world);
            if (point == null || player.isShiftKeyDown() || --pull.remaining == 0) {
                finishPull(player, null);
                return true;
            }
            return !applyHarpoonPull(player, point, effects, now);
        });
        effects.strikes.removeIf(strike -> strike.expiresAt <= now);
        effects.fallProtection.entrySet().removeIf(entry -> {
            if (!(world.getEntity(entry.getKey()) instanceof ServerPlayer player) || !player.isAlive()) {
                return true;
            }
            FallProtection protection = entry.getValue();
            return protection.expiresAt <= now || player.onGround() && protection.firstLandingTick <= now;
        });
        if (now % SYNC_PERIOD == 0) {
            List<EffectSync.Beam> beams = tethers.beams(world);
            effects.pulls.forEach((owner, pull) -> {
                if (world.getEntity(owner) instanceof ServerPlayer player) {
                    Vec3 point = pull.anchor.resolve(world);
                    if (point != null) beams.add(shotBeam(player, point, pull.beamId, pull.arm));
                }
            });
            effects.strikes.forEach(strike -> beams.add(strike.beam));
            EffectSync.broadcast(world, beams, wells.effects(world.getGameTime()));
        }
    }

    private static final class ActivePull {
        final TetherAnchor anchor;
        final UUID beamId;
        final HumanoidArm arm;
        int remaining = 100;

        ActivePull(TetherAnchor anchor, UUID beamId, HumanoidArm arm) {
            this.anchor = anchor;
            this.beamId = beamId;
            this.arm = arm;
        }
    }

    private record Strike(EffectSync.Beam beam, long expiresAt) {}
    private record FallProtection(long firstLandingTick, long expiresAt) {}

    private static final class WorldEffects {
        final Map<UUID, ActivePull> pulls = new HashMap<>();
        final Map<UUID, FallProtection> fallProtection = new HashMap<>();
        final List<Strike> strikes = new ArrayList<>();
    }
}
