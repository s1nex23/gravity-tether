package com.gravitytether.client;

import com.gravitytether.network.EffectSync;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector3f;

final class ClientGravityEffects {
    private static final Vec3 UP = new Vec3(0, 1, 0);
    private static final Vec3 RIGHT = new Vec3(1, 0, 0);
    private static final DustParticleOptions LIFT_DUST = new DustParticleOptions(new Vector3f(0.20F, 0.9F, 1.0F), 0.9F);
    private static final DustParticleOptions SINK_DUST = new DustParticleOptions(new Vector3f(0.66F, 0.27F, 1.0F), 0.9F);
    private static final int SHOT_COLOR = 0x49F3FF;
    private static final int LINK_COLOR = 0xAD63FF;
    private static final int ANCHOR_COLOR = 0x8EF6EA;

    private ClientLevel level;
    private Map<UUID, BeamMotion> beams = Map.of();
    private List<EffectSync.Well> wells = List.of();

    void clear() {
        level = null;
        beams = Map.of();
        wells = List.of();
    }

    void apply(Minecraft client, EffectSync.Snapshot snapshot) {
        ClientLevel world = client.level;
        if (world == null || !world.dimension().location().equals(snapshot.dimension())) {
            return;
        }
        if (world != level) {
            clear();
            level = world;
        }
        long time = world.getGameTime();
        Map<UUID, BeamMotion> incoming = new HashMap<>();
        for (EffectSync.Beam beam : snapshot.beams()) {
            BeamMotion previous = beams.get(beam.id());
            Vec3 from = previous == null ? beam.from() : previous.from(time);
            Vec3 to = previous == null ? beam.to() : previous.to(time);
            incoming.put(beam.id(), new BeamMotion(from, to, beam, time));
        }
        beams = incoming;
        wells = snapshot.wells();
    }

    void tick(Minecraft client) {
        ClientLevel world = client.level;
        if (world != level) {
            clear();
            return;
        }
        if (world == null || world.getGameTime() % 3 != 0) {
            return;
        }
        for (EffectSync.Well well : wells) {
            for (int index = 0; index < 3; index++) {
                double angle = world.random.nextDouble() * Math.PI * 2;
                double radius = 1.0 + world.random.nextDouble() * 6.5;
                Vec3 offset = new Vec3(Math.cos(angle) * radius, world.random.nextDouble() * 2.5 - 1.0,
                        Math.sin(angle) * radius);
                Vec3 point = well.center().add(offset);
                Vec3 velocity = well.lift() ? new Vec3(0, 0.22, 0) : offset.normalize().scale(-0.15);
                world.addParticle(well.lift() ? LIFT_DUST : SINK_DUST, point.x, point.y, point.z,
                        velocity.x, velocity.y, velocity.z);
            }
        }
    }

    void render(WorldRenderContext context) {
        if (level != context.world() || beams.isEmpty() || context.consumers() == null
                || context.matrixStack() == null) {
            return;
        }
        Vec3 camera = context.camera().getPosition();
        Matrix4f matrix = context.matrixStack().last().pose();
        VertexConsumer vertices = context.consumers().getBuffer(RenderType.debugQuads());
        double now = level.getGameTime() + context.tickDelta();
        for (BeamMotion beam : beams.values()) {
            Vec3 start = beamOrigin(beam, context, now).subtract(camera);
            Vec3 end = beam.to(now).subtract(camera);
            int kind = beam.target.kind();
            int color = kind == EffectSync.LINK ? LINK_COLOR : kind == EffectSync.ANCHOR ? ANCHOR_COLOR : SHOT_COLOR;
            double radius = kind == EffectSync.ANCHOR ? 0.055 : 0.028 + 0.009 * Math.sin(now * 0.62);
            tube(vertices, matrix, start, end, radius, color);
        }
    }

    private Vec3 beamOrigin(BeamMotion beam, WorldRenderContext context, double now) {
        if (beam.target.kind() != EffectSync.SHOT) return beam.from(now);
        if (!(level.getEntity(beam.target.shooterId()) instanceof Player shooter)) return beam.from(now);

        float partialTick = context.tickDelta();
        boolean firstPerson = context.camera().getEntity() == shooter && !context.camera().isDetached();
        Vec3 eye = firstPerson ? context.camera().getPosition() : shooter.getEyePosition(partialTick);
        float pitch = firstPerson ? context.camera().getXRot() : shooter.getViewXRot(partialTick);
        float yaw = firstPerson ? context.camera().getYRot() : shooter.getViewYRot(partialTick);
        Vec3 forward = Vec3.directionFromRotation(pitch, yaw);
        Vec3 right = Vec3.directionFromRotation(0, yaw + 90);
        Vec3 down = forward.cross(right);
        double side = beam.target.arm() == HumanoidArm.RIGHT ? 1 : -1;
        return eye.add(right.scale(side * (firstPerson ? 0.48 : 0.36)))
                .add(down.scale(firstPerson ? 0.38 : 0.62))
                .add(forward.scale(firstPerson ? 0.73 : 0.30));
    }

    private static void tube(VertexConsumer vertices, Matrix4f matrix, Vec3 start, Vec3 end, double radius, int color) {
        Vec3 direction = end.subtract(start).normalize();
        if (direction.lengthSqr() < 0.5) {
            return;
        }
        Vec3 horizontal = direction.cross(Math.abs(direction.y) > 0.9 ? RIGHT : UP).normalize().scale(radius);
        Vec3 vertical = direction.cross(horizontal).normalize().scale(radius);
        Vec3[] corners = { horizontal.add(vertical), vertical.subtract(horizontal),
                horizontal.add(vertical).scale(-1), horizontal.subtract(vertical) };
        for (int side = 0; side < corners.length; side++) {
            Vec3 first = corners[side];
            Vec3 second = corners[(side + 1) % corners.length];
            vertex(vertices, matrix, start.add(first), color);
            vertex(vertices, matrix, end.add(first), color);
            vertex(vertices, matrix, end.add(second), color);
            vertex(vertices, matrix, start.add(second), color);
        }
    }

    private static void vertex(VertexConsumer vertices, Matrix4f matrix, Vec3 point, int color) {
        vertices.vertex(matrix, (float) point.x, (float) point.y, (float) point.z)
                .color(color >> 16 & 255, color >> 8 & 255, color & 255, 255).endVertex();
    }

    private record BeamMotion(Vec3 startFrom, Vec3 startTo, EffectSync.Beam target, long begin) {
        Vec3 from(double now) {
            return startFrom.lerp(target.from(), progress(now));
        }

        Vec3 to(double now) {
            return startTo.lerp(target.to(), progress(now));
        }

        private double progress(double now) {
            return Math.max(0, Math.min(1, (now - begin) / 4.0));
        }
    }
}
