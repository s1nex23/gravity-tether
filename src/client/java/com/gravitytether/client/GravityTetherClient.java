package com.gravitytether.client;

import com.gravitytether.entity.GravityProjectiles;
import com.gravitytether.network.EffectSync;
import com.gravitytether.mechanic.GravityMechanics;
import com.gravitytether.mechanic.RepulsorDash;
import com.gravitytether.registry.ModContent;
import net.fabricmc.fabric.api.networking.v1.PacketByteBufs;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.phys.Vec3;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents;
import net.minecraft.client.renderer.entity.ThrownItemRenderer;

public final class GravityTetherClient implements ClientModInitializer {
    private LocalPlayer lastPlayer;
    private static LocalPlayer pendingRelease;
    private boolean jumpHeld;
    private int firstPressWindow;

    @Override
    public void onInitializeClient() {
        net.minecraft.client.gui.screens.MenuScreens.register(ModContent.GRAVITY_CHARGER_MENU,
                GravityChargerScreen::new);
        com.gravitytether.item.GravityTooltips.setShiftCheck(net.minecraft.client.gui.screens.Screen::hasShiftDown);
        EntityRendererRegistry.register(GravityProjectiles.HARPOON,
                context -> new ThrownItemRenderer<>(context, 0.9F, true));
        EntityRendererRegistry.register(GravityProjectiles.WELL_BEACON,
                context -> new ThrownItemRenderer<>(context, 0.9F, true));
        EntityRendererRegistry.register(GravityProjectiles.GRENADE,
                context -> new ThrownItemRenderer<>(context, 0.9F, true));
        GravityArmorRenderer.register();
        GravityArmorInput.initialize();
        ClientTickEvents.END_CLIENT_TICK.register(GravityArmorInput::tick);
        ClientTickEvents.START_CLIENT_TICK.register(this::checkDash);
        GravityGunInput.initialize();
        ClientTickEvents.START_CLIENT_TICK.register(GravityGunInput::tick);
        ClientGravityEffects effects = new ClientGravityEffects();
        ClientPlayNetworking.registerGlobalReceiver(GravityMechanics.HARPOON_PULL, (client, handler, buffer, sender) -> {
            Vec3 point = buffer.readBoolean() ? new Vec3(buffer.readDouble(), buffer.readDouble(), buffer.readDouble()) : null;
            client.execute(() -> {
                if (client.player == null || client.getConnection() != handler) return;
                if (point == null) pendingRelease = null;
                if (client.player != pendingRelease) {
                    ((GravityMechanics.PullState) client.player).gravitytether$refreshPull(point);
                }
            });
        });
        ClientPlayNetworking.registerGlobalReceiver(EffectSync.CHANNEL, (client, handler, buffer, sender) -> {
            EffectSync.Snapshot snapshot = EffectSync.read(buffer);
            client.execute(() -> effects.apply(client, snapshot));
        });
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> client.execute(effects::clear));
        ClientTickEvents.END_CLIENT_TICK.register(effects::tick);
        WorldRenderEvents.AFTER_ENTITIES.register(effects::render);
    }

    public static boolean releaseHarpoon(LocalPlayer player) {
        if (player == null || !ClientPlayNetworking.canSend(GravityMechanics.HARPOON_RELEASE)) return false;
        var state = (GravityMechanics.PullState) player;
        Vec3 point = state.gravitytether$pullPoint();
        if (point == null) return false;
        pendingRelease = player;
        state.gravitytether$refreshPull(null);
        player.setDeltaMovement(GravityMechanics.slingshotVelocity(player, point));
        player.fallDistance = 0;
        ClientPlayNetworking.send(GravityMechanics.HARPOON_RELEASE, PacketByteBufs.empty());
        return true;
    }

    private void checkDash(Minecraft client) {
        LocalPlayer player = client.player;
        boolean pressed = client.options.keyJump.isDown();
        if (player != pendingRelease) pendingRelease = null;
        if (player != null) {
            if (player == lastPlayer && client.screen == null && pressed && !jumpHeld && releaseHarpoon(player)) {
                firstPressWindow = 0;
                jumpHeld = true;
                return;
            }
            Vec3 point = ((GravityMechanics.PullState) player).gravitytether$pullPoint();
            if (point != null) GravityMechanics.applyHarpoonMotion(player, point);
        }
        if (player != lastPlayer || player == null || client.screen != null || !RepulsorDash.hasBoots(player)) {
            lastPlayer = player;
            firstPressWindow = 0;
            jumpHeld = pressed;
            return;
        }
        if (firstPressWindow > 0) firstPressWindow--;
        if (pressed && !jumpHeld) {
            if (!player.onGround() && firstPressWindow > 0
                    && !player.getCooldowns().isOnCooldown(ModContent.REPULSOR_BOOTS)
                    && ClientPlayNetworking.canSend(RepulsorDash.CHANNEL)) {
                ClientPlayNetworking.send(RepulsorDash.CHANNEL, PacketByteBufs.empty());
                firstPressWindow = 0;
            } else {
                firstPressWindow = 7;
            }
        }
        jumpHeld = pressed;
    }
}
