package com.gravitytether.mechanic;

import com.gravitytether.GravityTether;
import com.gravitytether.item.GravityEnergy;
import com.gravitytether.registry.ModContent;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;

public final class RepulsorDash {
    public static final ResourceLocation CHANNEL = GravityTether.id("repulsor_dash");

    private RepulsorDash() {}

    public static boolean hasBoots(Player player) {
        var boots = player.getItemBySlot(EquipmentSlot.FEET);
        return boots.is(ModContent.REPULSOR_BOOTS) && GravityEnergy.canSpend(player, boots, 1);
    }

    static void initialize() {
        ServerPlayNetworking.registerGlobalReceiver(CHANNEL, (server, player, handler, buffer, sender) -> {
            if (!buffer.isReadable()) server.execute(() -> dash(player));
        });
    }

    private static void dash(ServerPlayer player) {
        if (!player.isAlive() || player.isSpectator() || player.onGround() || player.isPassenger()
                || player.getAbilities().flying || player.isInWaterOrBubble() || player.onClimbable()
                || !hasBoots(player) || player.getCooldowns().isOnCooldown(ModContent.REPULSOR_BOOTS)) return;

        if (!GravityEnergy.spend(player, player.getItemBySlot(EquipmentSlot.FEET), 150)) return;

        player.getCooldowns().addCooldown(ModContent.REPULSOR_BOOTS, 40);
        player.setDeltaMovement(player.getLookAngle().scale(1.5));
        player.hurtMarked = true;
        player.fallDistance = 0;
        player.serverLevel().sendParticles(ParticleTypes.SOUL_FIRE_FLAME, player.getX(),
                player.getY() + 0.25, player.getZ(), 24, 0.3, 0.2, 0.3, 0.08);
    }
}
