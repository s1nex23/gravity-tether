package com.gravitytether.client;

import com.gravitytether.mechanic.GravityGun;
import com.gravitytether.registry.ModContent;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.PacketByteBufs;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.FallingBlockEntity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.Vec3;

public final class GravityGunInput {
    private static boolean active;
    private static boolean fired;
    private static int heldBlock = -1;
    private static ClientLevel heldLevel;

    private GravityGunInput() {}

    public static void initialize() {
        ClientPlayNetworking.registerGlobalReceiver(GravityGun.HELD_BLOCK, (client, handler, buffer, sender) -> {
            int id = buffer.readVarInt();
            client.execute(() -> {
                heldBlock = id;
                heldLevel = id < 0 ? null : client.level;
            });
        });
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> client.execute(() -> {
            active = false;
            fired = false;
            clearHeldBlock();
        }));
    }

    public static boolean predictsPosition(Entity entity) {
        Minecraft client = Minecraft.getInstance();
        return active && heldLevel != null && heldLevel == client.level && entity.level() == heldLevel
                && entity.getId() == heldBlock && entity instanceof FallingBlockEntity
                && entity.isAlive() && equipped(client);
    }

    public static Vec3 renderOffset(Entity block, float partialTick) {
        Minecraft client = Minecraft.getInstance();
        var eye = client.player.getEyePosition(partialTick);
        var target = eye.add(client.player.getViewVector(partialTick).scale(GravityGun.HOLD_DISTANCE));
        var center = client.level.clip(new ClipContext(eye, target, ClipContext.Block.COLLIDER,
                ClipContext.Fluid.NONE, client.player)).getLocation();
        // Сетевая позиция остаётся доступной ванильной логике падения и запуска.
        return center.add(0, -block.getBbHeight() / 2, 0).subtract(
                Mth.lerp((double) partialTick, block.xOld, block.getX()),
                Mth.lerp((double) partialTick, block.yOld, block.getY()),
                Mth.lerp((double) partialTick, block.zOld, block.getZ()));
    }

    private static void clearHeldBlock() {
        heldBlock = -1;
        heldLevel = null;
    }

    public static void tick(Minecraft client) {
        boolean down = client.options.keyUse.isDown();
        if (!down) fired = false;
        boolean use = down && !fired && client.screen == null && equipped(client);
        if (use || active) send(use, false);
        active = use;
        if (!use || heldLevel != client.level) clearHeldBlock();
    }

    public static boolean attack(Minecraft client) {
        if (!active || !equipped(client) || !client.options.keyUse.isDown()) return false;
        fired = true;
        active = false;
        clearHeldBlock();
        send(true, true);
        return true;
    }

    private static boolean equipped(Minecraft client) {
        return client.player != null && !client.player.isSpectator()
                && client.player.getMainHandItem().is(ModContent.GRAVITY_GUN)
                && ClientPlayNetworking.canSend(GravityGun.CHANNEL);
    }

    private static void send(boolean use, boolean fire) {
        if (!ClientPlayNetworking.canSend(GravityGun.CHANNEL)) return;
        var buffer = PacketByteBufs.create();
        buffer.writeBoolean(use);
        buffer.writeBoolean(fire);
        ClientPlayNetworking.send(GravityGun.CHANNEL, buffer);
    }
}
