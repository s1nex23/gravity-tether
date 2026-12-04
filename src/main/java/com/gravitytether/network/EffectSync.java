package com.gravitytether.network;

import com.gravitytether.GravityTether;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.fabricmc.fabric.api.networking.v1.PacketByteBufs;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.phys.Vec3;

public final class EffectSync {
    public static final ResourceLocation CHANNEL = GravityTether.id("effects");
    public static final int SHOT = 0;
    public static final int LINK = 1;
    public static final int ANCHOR = 2;
    private static final double TRACKING_RANGE_SQUARED = 64 * 64;
    private static final int MAX_BEAMS = 128;
    private static final int MAX_WELLS = 64;

    private EffectSync() {}

    public static void broadcast(ServerLevel world, List<Beam> beams, List<Well> wells) {
        for (ServerPlayer player : world.players()) {
            if (!ServerPlayNetworking.canSend(player, CHANNEL)) {
                continue;
            }
            Vec3 position = player.position();
            List<Beam> nearbyBeams = beams.stream().filter(beam -> close(position, beam))
                    .limit(MAX_BEAMS).toList();
            List<Well> nearbyWells = wells.stream()
                    .filter(well -> position.distanceToSqr(well.center) < TRACKING_RANGE_SQUARED)
                    .limit(MAX_WELLS).toList();
            FriendlyByteBuf buffer = PacketByteBufs.create();
            buffer.writeResourceLocation(world.dimension().location());
            buffer.writeVarInt(nearbyBeams.size());
            for (Beam beam : nearbyBeams) {
                buffer.writeUUID(beam.id);
                writePoint(buffer, beam.from);
                writePoint(buffer, beam.to);
                buffer.writeByte(beam.kind);
                if (beam.kind == SHOT) {
                    buffer.writeVarInt(beam.shooterId);
                    buffer.writeBoolean(beam.arm == HumanoidArm.LEFT);
                }
            }
            buffer.writeVarInt(nearbyWells.size());
            for (Well well : nearbyWells) {
                buffer.writeUUID(well.id);
                writePoint(buffer, well.center);
                buffer.writeBoolean(well.lift);
            }
            ServerPlayNetworking.send(player, CHANNEL, buffer);
        }
    }

    private static boolean close(Vec3 position, Beam beam) {
        Vec3 span = beam.to.subtract(beam.from);
        double progress = span.lengthSqr() < 0.000001 ? 0
                : Math.max(0, Math.min(1, position.subtract(beam.from).dot(span) / span.lengthSqr()));
        return beam.from.add(span.scale(progress)).distanceToSqr(position) <= TRACKING_RANGE_SQUARED;
    }

    public static Snapshot read(FriendlyByteBuf buffer) {
        ResourceLocation dimension = buffer.readResourceLocation();
        int beamCount = buffer.readVarInt();
        if (beamCount < 0 || beamCount > MAX_BEAMS) {
            throw new IllegalArgumentException("Invalid beam count");
        }
        List<Beam> beams = new ArrayList<>(beamCount);
        for (int index = 0; index < beamCount; index++) {
            UUID id = buffer.readUUID();
            Vec3 from = readPoint(buffer);
            Vec3 to = readPoint(buffer);
            int kind = buffer.readUnsignedByte();
            if (kind == SHOT) {
                int shooterId = buffer.readVarInt();
                HumanoidArm arm = buffer.readBoolean() ? HumanoidArm.LEFT : HumanoidArm.RIGHT;
                beams.add(new Beam(id, from, to, kind, shooterId, arm));
            } else {
                beams.add(new Beam(id, from, to, kind));
            }
        }
        int wellCount = buffer.readVarInt();
        if (wellCount < 0 || wellCount > MAX_WELLS) {
            throw new IllegalArgumentException("Invalid well count");
        }
        List<Well> wells = new ArrayList<>(wellCount);
        for (int index = 0; index < wellCount; index++) {
            wells.add(new Well(buffer.readUUID(), readPoint(buffer), buffer.readBoolean()));
        }
        return new Snapshot(dimension, List.copyOf(beams), List.copyOf(wells));
    }

    private static void writePoint(FriendlyByteBuf buffer, Vec3 point) {
        buffer.writeDouble(point.x).writeDouble(point.y).writeDouble(point.z);
    }

    private static Vec3 readPoint(FriendlyByteBuf buffer) {
        return new Vec3(buffer.readDouble(), buffer.readDouble(), buffer.readDouble());
    }

    public record Beam(UUID id, Vec3 from, Vec3 to, int kind, int shooterId, HumanoidArm arm) {
        public Beam(UUID id, Vec3 from, Vec3 to, int kind) {
            this(id, from, to, kind, -1, HumanoidArm.RIGHT);
        }
    }
    public record Well(UUID id, Vec3 center, boolean lift) {}
    public record Snapshot(ResourceLocation dimension, List<Beam> beams, List<Well> wells) {}
}
