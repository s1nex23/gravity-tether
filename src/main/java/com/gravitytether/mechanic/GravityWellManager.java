package com.gravitytether.mechanic;

import com.gravitytether.item.GravityChargerEntity;
import net.minecraft.core.Direction;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import com.gravitytether.network.EffectSync;
import com.gravitytether.registry.ModContent;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.WeakHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

public final class GravityWellManager {
    public static final int DURATION = 240;
    public static final double RADIUS = 8.0;
    private static final Map<ServerLevel, GravityWellManager> WORLDS = new WeakHashMap<>();

    private final Map<UUID, Field> fields = new LinkedHashMap<>();

    private final Map<UUID, FallOrigin> fallOrigins = new HashMap<>();
    private final Map<UUID, PointPull> pointPulls = new HashMap<>();

    private record FallOrigin(BlockPos well, long expiresAt) {}
    private record PointPull(Vec3 center, long expiresAt) {}

    public static void pullToPoint(ServerLevel world, Mob mob, Vec3 center) {
        of(world).pointPulls.put(mob.getUUID(), new PointPull(center, world.getGameTime() + 14));
        moveTowardPoint(mob, center);
    }

    private static void moveTowardPoint(Mob mob, Vec3 center) {
        Vec3 offset = center.subtract(mob.position());
        Vec3 velocity = GravityMechanics.limit(offset.scale(0.35), 1.65);
        double lift = mob.onGround() && offset.horizontalDistanceSqr() > 0.25 ? 0.18 : 0;
        mob.setDeltaMovement(velocity.x, velocity.y + lift, velocity.z);
        mob.hurtMarked = true;
    }

    static void creditFallDeath(LivingEntity entity, DamageSource source) {
        if (!(entity instanceof Mob mob) || !(mob.level() instanceof ServerLevel world)) return;
        GravityWellManager manager = WORLDS.get(world);
        if (manager == null) return;
        FallOrigin origin = manager.fallOrigins.remove(mob.getUUID());
        if (origin == null || !source.is(DamageTypeTags.IS_FALL)
                || origin.expiresAt < world.getGameTime() || !world.hasChunkAt(origin.well)
                || !world.getBlockState(origin.well).is(ModContent.GRAVITY_WELL)) return;

        for (Direction side : Direction.values()) {
            BlockPos neighbor = origin.well.relative(side);
            if (world.hasChunkAt(neighbor) && world.getBlockEntity(neighbor) instanceof GravityChargerEntity charger) {
                charger.addEnergy(150);
            }
        }
    }

    private void trackFall(ServerLevel world, Field field, Mob mob) {
        if (field.block != null) {
            fallOrigins.put(mob.getUUID(), new FallOrigin(field.block, world.getGameTime() + 200));
        }
    }

    public static GravityWellManager of(ServerLevel world) {
        return WORLDS.computeIfAbsent(world, ignored -> new GravityWellManager());
    }

    static void unload(ServerLevel world) {
        WORLDS.remove(world);
    }

    public static void place(ServerLevel world, Vec3 center, boolean lift) {
        add(world, center, lift, null, false);
    }

    public static void placeMini(ServerLevel world, Vec3 center) {
        add(world, center, false, null, true);
    }

    public static void activateBlock(ServerLevel world, BlockPos block, boolean lift) {
        activateBlock(world, block, lift, false, false);
    }

    public static void activateBlock(ServerLevel world, BlockPos block, boolean lift, boolean slam,
            boolean automatic) {
        of(world).fields.values().removeIf(field -> block.equals(field.block));
        add(world, Vec3.atCenterOf(block).add(0, 0.65, 0), lift, block.immutable(), false, slam, automatic);
    }

    public static boolean hasActiveBlockField(ServerLevel world, BlockPos block) {
        return of(world).fields.values().stream()
                .anyMatch(field -> block.equals(field.block) && field.expiresAt > world.getGameTime());
    }

    public static void keepAutomaticField(ServerLevel world, BlockPos block, boolean lift) {
        if (of(world).fields.values().stream().noneMatch(field -> block.equals(field.block) && field.automatic)) {
            activateBlock(world, block, lift, false, true);
        }
    }

    private static void add(ServerLevel world, Vec3 center, boolean lift, BlockPos block, boolean mini) {
        add(world, center, lift, block, mini, false, false);
    }

    private static void add(ServerLevel world, Vec3 center, boolean lift, BlockPos block, boolean mini,
            boolean slam, boolean automatic) {
        if (!world.hasChunkAt(BlockPos.containing(center))) {
            return;
        }
        long now = world.getGameTime();
        long expiresAt = automatic ? Long.MAX_VALUE : now + (slam ? 80 : mini ? 60 : DURATION);
        of(world).fields.put(UUID.randomUUID(), new Field(center, lift, expiresAt, block, mini,
                slam, automatic, now + 50, new HashMap<>()));
        world.playSound(null, center.x, center.y, center.z, ModContent.WELL_ACTIVATE,
                SoundSource.BLOCKS, 0.85F, lift ? 1.15F : 0.75F);
    }

    public int activeFieldCount() {
        return fields.size();
    }

    void tick(ServerLevel world) {
        long now = world.getGameTime();
        pointPulls.entrySet().removeIf(entry -> {
            PointPull pull = entry.getValue();
            if (pull.expiresAt <= now || !(world.getEntity(entry.getKey()) instanceof Mob mob)
                    || !mob.isAlive()) return true;
            moveTowardPoint(mob, pull.center);
            return false;
        });
        fallOrigins.entrySet().removeIf(entry ->
                !(world.getEntity(entry.getKey()) instanceof Mob mob) || !mob.isAlive()
                || mob.onGround() && mob.getDeltaMovement().y <= 0
                || entry.getValue().expiresAt < now);
        Map<Entity, Vec3> accelerations = new HashMap<>();
        Iterator<Field> fieldsIterator = fields.values().iterator();
        while (fieldsIterator.hasNext()) {
            Field field = fieldsIterator.next();
            if (field.expiresAt <= world.getGameTime() || !world.hasChunkAt(BlockPos.containing(field.center))
                    || field.block != null && (!world.hasChunkAt(field.block)
                    || !world.getBlockState(field.block).is(ModContent.GRAVITY_WELL))) {
                fieldsIterator.remove();
                continue;
            }
            if (field.slam) {
                tickSlam(world, field);
                continue;
            }
            if (field.automatic && field.lift) {
                for (Mob mob : nearbyMobs(world, field.center)) {
                    if (mob.onGround()) {
                        setVerticalSpeed(mob, 1.65);
                        trackFall(world, field, mob);
                    }
                }
                continue;
            }
            double radius = field.mini ? 6.0 : RADIUS;
            AABB area = new AABB(field.center, field.center).inflate(radius);
            for (Entity target : world.getEntities((Entity) null, area, entity -> field.mini ? entity instanceof Mob && entity.isAlive() : accepts(entity, field.lift))) {
                Vec3 toward = field.center.subtract(target.position().add(0, target.getBbHeight() * 0.4, 0));
                double distanceSquared = toward.lengthSqr();
                if (distanceSquared > radius * radius) {
                    continue;
                }
                double strength = 1.0 - Math.sqrt(distanceSquared) / radius;
                Vec3 velocity = target.getDeltaMovement();
                Vec3 force = field.lift
                        ? new Vec3(0, (0.13 + 0.12 * strength) - velocity.y * 0.18, 0)
                        : toward.normalize().scale(0.06 + 0.17 * strength).subtract(velocity.scale(0.24));
                if (!field.lift && !field.mini && target instanceof LivingEntity) {
                    force = force.add(toward.normalize().scale(0.06 + 0.13 * strength)).add(0, 0.05, 0);
                    target.hurtMarked = true;
                }
                if (field.lift && target instanceof Mob mob) trackFall(world, field, mob);
                accelerations.merge(target, force, Vec3::add);
            }
        }
        accelerations.forEach((entity, acceleration) ->
                GravityMechanics.accelerate(entity, GravityMechanics.limit(acceleration, 0.25), 0.85));
    }

    private static List<Mob> nearbyMobs(ServerLevel world, Vec3 center) {
        return world.getEntitiesOfClass(Mob.class, new AABB(center, center).inflate(RADIUS),
                mob -> mob.isAlive() && !mob.isPassenger() && mob.position().distanceToSqr(center) <= RADIUS * RADIUS);
    }

    private void tickSlam(ServerLevel world, Field field) {
        boolean descending = world.getGameTime() >= field.slamAt;
        if (!descending) {
            for (Mob mob : nearbyMobs(world, field.center)) {
                field.targets.putIfAbsent(mob.getUUID(), mob.getY() + 13.0);
            }
        }
        field.targets.entrySet().removeIf(target -> {
            if (!(world.getEntity(target.getKey()) instanceof Mob mob) || !mob.isAlive()
                    || mob.isPassenger() || descending && mob.onGround()) {
                return true;
            }
            double speed = descending ? -2.0 : Math.max(0.08, Math.min(0.65, (target.getValue() - mob.getY()) * 0.3));
            setVerticalSpeed(mob, speed);
            trackFall(world, field, mob);
            return false;
        });
    }

    private static void setVerticalSpeed(Mob mob, double speed) {
        Vec3 velocity = mob.getDeltaMovement();
        mob.setDeltaMovement(velocity.x, speed, velocity.z);
        mob.hurtMarked = true;
    }

    private static boolean accepts(Entity entity, boolean lift) {
        return entity.isAlive() && !entity.isPassenger() && (entity instanceof ItemEntity
                || (!lift && entity instanceof LivingEntity && !(entity instanceof Player))
                || entity instanceof Mob || lift && entity instanceof ServerPlayer player
                && !player.isSpectator() && !player.getAbilities().flying);
    }

    List<EffectSync.Well> effects(long gameTime) {
        List<EffectSync.Well> result = new ArrayList<>();
        fields.forEach((id, field) -> result.add(new EffectSync.Well(id, field.center,
                field.lift || field.slam && gameTime < field.slamAt)));
        return result;
    }

    private record Field(Vec3 center, boolean lift, long expiresAt, BlockPos block, boolean mini,
            boolean slam, boolean automatic, long slamAt, Map<UUID, Double> targets) {}
}
