package com.gravitytether.client;

import com.gravitytether.mechanic.GravityArmor;
import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.networking.v1.PacketByteBufs;
import net.minecraft.client.Minecraft;
import net.minecraft.client.KeyMapping;
import net.minecraft.world.phys.Vec3;
import org.lwjgl.glfw.GLFW;

public final class GravityArmorInput {
    private static KeyMapping hoverToggle;

    private GravityArmorInput() {}

    public static void initialize() {
        hoverToggle = KeyBindingHelper.registerKeyBinding(new KeyMapping("key.gravitytether.hover",
                InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_V, "key.categories.movement"));
    }

    public static void tick(Minecraft client) {
        while (hoverToggle.consumeClick()) {
            if (client.player != null && client.screen == null
                    && ClientPlayNetworking.canSend(GravityArmor.HOVER_TOGGLE)) {
                ClientPlayNetworking.send(GravityArmor.HOVER_TOGGLE, PacketByteBufs.empty());
            }
        }
        if (client.player == null || client.screen != null || !client.options.keyJump.isDown()
                || !GravityArmor.canGlide(client.player) || !ClientPlayNetworking.canSend(GravityArmor.GLIDE_INPUT)) return;
        int strafe = (int) Math.signum(client.player.input.leftImpulse);
        int forward = (int) Math.signum(client.player.input.forwardImpulse);
        var buffer = PacketByteBufs.create();
        buffer.writeByte(strafe);
        buffer.writeByte(forward);
        ClientPlayNetworking.send(GravityArmor.GLIDE_INPUT, buffer);
        GravityArmor.glide(client.player, new Vec3(strafe, 0, forward));
    }
}
