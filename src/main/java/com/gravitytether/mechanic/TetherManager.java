package com.gravitytether.mechanic;

import com.gravitytether.network.EffectSync;
import com.gravitytether.registry.ModContent;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.WeakHashMap;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

public final class TetherManager {
    public static final int LINK_DURATION = 200;
    private static final double MAX_DISTANCE_SQUARED = 48 * 48;
    private static final Map<ServerLevel, TetherManager> WORLDS = new WeakHashMap<>();

    private final Map<UUID, Pending> pending = new HashMap<>();
    private final Map<UUID, Link> links = new LinkedHashMap<>();

    public static TetherManager of(ServerLevel world) {
        return WORLDS.computeIfAbsent(world, ignored -> new TetherManager());
    }

    static void unload(ServerLevel world) {
        WORLDS.remove(world);
    }

    static void removePlayer(ServerLevel world, UUID owner) {
        TetherManager manager = WORLDS.get(world);
        if (manager != null) {
            manager.pending.remove(owner);
            manager.links.values().removeIf(link -> link.owner.equals(owner));
        }
    }

    public static void hit(ServerPlayer player, TetherAnchor anchor) {
        ServerLevel world = player.serverLevel();
        TetherManager manager = of(world);
        Vec3 secondPoint = anchor.resolve(world);
        if (secondPoint == null) {
            message(player, "invalid");
            return;
        }

        UUID owner = player.getUUID();
        Pending first = manager.pending.get(owner);
        Vec3 firstPoint = first == null ? null : first.anchor.resolve(world);
        if (firstPoint == null || first.expiresAt <= world.getGameTime()) {
            manager.pending.put(owner, new Pending(UUID.randomUUID(), anchor, world.getGameTime() + LINK_DURATION));
            message(player, "anchor");
            return;
        }
        if (first.anchor.sameTarget(anchor) || firstPoint.distanceToSqr(secondPoint) > MAX_DISTANCE_SQUARED) {
            message(player, "invalid");
            return;
        }

        manager.pending.remove(owner);
        manager.links.put(first.id, new Link(first.id, owner, first.anchor, anchor,
                world.getGameTime() + LINK_DURATION));
        world.playSound(null, secondPoint.x, secondPoint.y, secondPoint.z,
                ModContent.TETHER_LINK, SoundSource.PLAYERS, 0.8F, 1.0F);
        message(player, "link");
    }

    private static void message(ServerPlayer player, String state) {
        player.displayClientMessage(Component.translatable("message.gravitytether.tether." + state), true);
    }

    public int activeLinkCount() {
        return links.size();
    }

    void tick(ServerLevel world) {
        long now = world.getGameTime();
        pending.entrySet().removeIf(entry -> !ownerPresent(world, entry.getKey())
                || entry.getValue().expiresAt <= now || entry.getValue().anchor.resolve(world) == null);
        var iterator = links.entrySet().iterator();
        while (iterator.hasNext()) {
            Link link = iterator.next().getValue();
            Vec3 from = link.first.resolve(world);
            Vec3 to = link.second.resolve(world);
            if (!ownerPresent(world, link.owner) || link.expiresAt <= now || from == null || to == null
                    || from.distanceToSqr(to) > MAX_DISTANCE_SQUARED * 1.5) {
                iterator.remove();
                continue;
            }
            applyLink(world, link, from, to);
        }
    }

    private static boolean ownerPresent(ServerLevel world, UUID owner) {
        return world.getEntity(owner) instanceof ServerPlayer player && player.isAlive();
    }

    private static void applyLink(ServerLevel world, Link link, Vec3 from, Vec3 to) {
        LivingEntity first = link.first.living(world);
        LivingEntity second = link.second.living(world);
        if (first != null && second != null) {
            Vec3 separation = to.subtract(from);
            if (first.getBoundingBox().inflate(0.06).intersects(second.getBoundingBox())) {
                if (!link.collided) {
                    link.collided = true;
                    first.hurt(world.damageSources().flyIntoWall(), 4.0F);
                    second.hurt(world.damageSources().flyIntoWall(), 4.0F);
                }
                return;
            }
            GravityMechanics.pull(first, separation, 0.30, 0.9);
            GravityMechanics.pull(second, separation.scale(-1), 0.30, 0.9);
        } else if (first != null) {
            pullToBlock(first, link.second, from, to);
        } else if (second != null) {
            pullToBlock(second, link.first, to, from);
        }
    }

    private static void pullToBlock(LivingEntity mob, TetherAnchor anchor, Vec3 mobPoint, Vec3 blockPoint) {
        Vec3 target = anchor instanceof TetherAnchor.BlockAnchor block && block.face() == Direction.DOWN
                ? blockPoint.add(0, -Math.max(0.7, mob.getBbHeight() * 0.6), 0) : blockPoint;
        Vec3 delta = target.subtract(mobPoint);
        Vec3 desired = GravityMechanics.limit(delta.scale(0.26), 0.65);
        if (target.y > mobPoint.y - 0.6 && anchor instanceof TetherAnchor.BlockAnchor block
                && block.face() == Direction.DOWN) {
            desired = desired.add(0, 0.09, 0);
        }
        GravityMechanics.accelerate(mob, desired.subtract(mob.getDeltaMovement()).scale(0.45), 0.85);
    }

    List<EffectSync.Beam> beams(ServerLevel world) {
        List<EffectSync.Beam> result = new ArrayList<>();
        for (Link link : links.values()) {
            Vec3 from = link.first.resolve(world);
            Vec3 to = link.second.resolve(world);
            if (from != null && to != null) {
                result.add(new EffectSync.Beam(link.id, from, to, EffectSync.LINK));
            }
        }
        pending.forEach((owner, anchor) -> {
            Vec3 point = anchor.anchor.resolve(world);
            if (point != null) {
                result.add(new EffectSync.Beam(anchor.id, point, point.add(0, 0.35, 0), EffectSync.ANCHOR));
            }
        });
        return result;
    }

    private record Pending(UUID id, TetherAnchor anchor, long expiresAt) {}

    private static final class Link {
        final UUID id;
        final UUID owner;
        final TetherAnchor first;
        final TetherAnchor second;
        final long expiresAt;
        boolean collided;

        Link(UUID id, UUID owner, TetherAnchor first, TetherAnchor second, long expiresAt) {
            this.id = id;
            this.owner = owner;
            this.first = first;
            this.second = second;
            this.expiresAt = expiresAt;
        }
    }
}
