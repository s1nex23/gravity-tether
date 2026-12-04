package com.gravitytether.item;

import com.gravitytether.GravityTether;
import com.gravitytether.mechanic.GravityWellManager;
import com.gravitytether.registry.ModContent;
import java.util.List;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.*;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

public final class GravitySwordItem extends SwordItem {
    public static final ResourceLocation MODE_INPUT = GravityTether.id("sword_mode");
    private static final String PULL_MODE = "GravitySwordPull";
    private static final double RADIUS = 5;
    private static final int COST = 150;

    public GravitySwordItem(Properties properties) {
        super(Tiers.NETHERITE, 3, -2.4F, properties);
    }

    public static void initialize() {
        ServerPlayNetworking.registerGlobalReceiver(MODE_INPUT, (server, player, handler, buffer, sender) -> {
            if (buffer.readableBytes() != 1) return;
            InteractionHand hand = buffer.readBoolean() ? InteractionHand.OFF_HAND : InteractionHand.MAIN_HAND;
            server.execute(() -> toggleMode(player, hand));
        });
    }

    public static void toggleMode(Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (player.level().isClientSide || !player.isAlive() || player.isSpectator()
                || !stack.is(ModContent.GRAVITY_SWORD)) return;
        stack.getOrCreateTag().putBoolean(PULL_MODE, !pullMode(stack));
        player.displayClientMessage(mode(stack), true);
    }

    private static boolean pullMode(ItemStack stack) {
        return stack.hasTag() && stack.getTag().getBoolean(PULL_MODE);
    }

    private static Component mode(ItemStack stack) {
        return Component.translatable(pullMode(stack) ? "message.gravitytether.sword.pull"
                : "message.gravitytether.sword.wave");
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (!player.isShiftKeyDown()) return InteractionResultHolder.pass(stack);
        if (!player.isAlive() || player.isSpectator() || player.getCooldowns().isOnCooldown(this)
                || !GravityEnergy.canSpend(player, stack, COST)) {
            return InteractionResultHolder.fail(stack);
        }
        if (level instanceof ServerLevel server && GravityEnergy.spend(player, stack, COST)) {
            player.getCooldowns().addCooldown(this, 60);
            if (pullMode(stack)) pull(server, player);
            else repel(server, player);
        }
        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
    }

    private static void repel(ServerLevel server, Player player) {
        for (int particle = 0; particle < 64; particle++) {
            double angle = 2 * Math.PI * particle / 64;
            double x = Math.cos(angle);
            double z = Math.sin(angle);
            server.sendParticles(ParticleTypes.ELECTRIC_SPARK,
                    player.getX() + x * 4.5, player.getY() + 0.45, player.getZ() + z * 4.5,
                    0, x * 0.25, 0.04, z * 0.25, 1);
            server.sendParticles(ParticleTypes.PORTAL,
                    player.getX() + x * 2.5, player.getY() + 0.7, player.getZ() + z * 2.5,
                    0, x * 0.35, 0.12, z * 0.35, 1);
        }
        for (Mob mob : nearbyMobs(server, player)) {
            if (!(mob instanceof Enemy) || player.isAlliedTo(mob)) continue;
            mob.hurt(server.damageSources().playerAttack(player), 6.0F);
            Vec3 away = mob.position().subtract(player.position()).multiply(1, 0, 1).normalize();
            if (away.lengthSqr() == 0) away = Vec3.directionFromRotation(0, player.getYRot());
            mob.push(away.x * 1.6, 0.55, away.z * 1.6);
            mob.hurtMarked = true;
        }
    }

    private static void pull(ServerLevel server, Player player) {
        Vec3 center = player.position().add(Vec3.directionFromRotation(0, player.getYRot()).scale(2.5));
        server.sendParticles(ParticleTypes.REVERSE_PORTAL, center.x, center.y + 0.6, center.z,
                40, 0.3, 0.35, 0.3, 0.12);
        for (Mob mob : nearbyMobs(server, player)) {
            GravityWellManager.pullToPoint(server, mob, center);
            mob.addEffect(new MobEffectInstance(MobEffects.GLOWING, 100, 0), player);
        }
    }

    private static List<Mob> nearbyMobs(ServerLevel server, Player player) {
        return server.getEntitiesOfClass(Mob.class, player.getBoundingBox().inflate(RADIUS),
                target -> target.isAlive() && player.distanceToSqr(target) <= RADIUS * RADIUS);
    }

    @Override public boolean isBarVisible(ItemStack stack) { return true; }
    @Override public int getBarWidth(ItemStack stack) { return GravityEnergy.barWidth(stack); }
    @Override public int getBarColor(ItemStack stack) { return GravityEnergy.COLOR; }

    @Override
    public void appendHoverText(ItemStack stack, Level level, List<Component> tooltip, TooltipFlag flag) {
        GravityTooltips.append(stack, tooltip);
        tooltip.add(GravityEnergy.tooltip(stack));
        tooltip.add(mode(stack));
    }
}
