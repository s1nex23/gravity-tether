package com.gravitytether.mechanic;

import com.gravitytether.GravityTether;
import com.gravitytether.item.GravityEnergy;
import com.gravitytether.registry.ModContent;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import java.util.UUID;

public final class GravityArmor {
    public static final ResourceLocation GLIDE_INPUT = GravityTether.id("armor_glide");
    public static final ResourceLocation HOVER_TOGGLE = GravityTether.id("armor_hover_toggle");
    private static final String HOVER_ENABLED = "GravityHoverEnabled";
    private static final UUID SPEED_ID = UUID.fromString("836a766e-0344-4412-aa27-ad5dcba36934");
    private static final AttributeModifier SPEED = new AttributeModifier(SPEED_ID,
            "Gravity leggings sprint", 0.35, AttributeModifier.Operation.MULTIPLY_TOTAL);

    private GravityArmor() {}

    public interface GlideInput {
        void gravitytether$refreshGlide(int until, Vec3 input);
        Vec3 gravitytether$glideInput(int tick);
    }

    public static void initialize() {
        ServerPlayNetworking.registerGlobalReceiver(HOVER_TOGGLE, (server, player, handler, buffer, sender) ->
                server.execute(() -> toggleHover(player)));
        ServerPlayNetworking.registerGlobalReceiver(GLIDE_INPUT, (server, player, handler, buffer, sender) -> {
            if (buffer.readableBytes() != 2) return;
            Vec3 input = new Vec3(Integer.signum(buffer.readByte()), 0, Integer.signum(buffer.readByte()));
            server.execute(() -> {
                if (canGlide(player)) ((GlideInput) player).gravitytether$refreshGlide(server.getTickCount() + 4, input);
            });
        });
        ServerTickEvents.END_WORLD_TICK.register(level -> {
            for (ServerPlayer player : level.players()) tick(player);
        });
    }

    private static boolean hoverEnabled(ItemStack stack) {
        return stack.hasTag() && stack.getTag().getBoolean(HOVER_ENABLED);
    }

    private static void toggleHover(ServerPlayer player) {
        ItemStack chest = player.getItemBySlot(EquipmentSlot.CHEST);
        if (!player.isAlive() || player.isSpectator() || !chest.is(ModContent.GRAVITY_CHESTPLATE)) return;
        boolean enabled = !hoverEnabled(chest);
        chest.getOrCreateTag().putBoolean(HOVER_ENABLED, enabled);
        ((GlideInput) player).gravitytether$refreshGlide(-1, Vec3.ZERO);
        player.displayClientMessage(Component.translatable(enabled ? "message.gravitytether.hover.on"
                : "message.gravitytether.hover.off"), true);
    }

    public static boolean hasFullSet(Player player) {
        return player.getItemBySlot(EquipmentSlot.HEAD).is(ModContent.GRAVITY_HELMET)
                && player.getItemBySlot(EquipmentSlot.CHEST).is(ModContent.GRAVITY_CHESTPLATE)
                && player.getItemBySlot(EquipmentSlot.LEGS).is(ModContent.GRAVITY_LEGGINGS)
                && player.getItemBySlot(EquipmentSlot.FEET).is(ModContent.REPULSOR_BOOTS);
    }

    private static void tick(ServerPlayer player) {
        boolean active = player.isAlive() && !player.isSpectator();
        var speed = player.getAttribute(Attributes.MOVEMENT_SPEED);
        boolean boost = active && player.isSprinting()
                && player.getItemBySlot(EquipmentSlot.LEGS).is(ModContent.GRAVITY_LEGGINGS);
        if (boost && !speed.hasModifier(SPEED)) speed.addTransientModifier(SPEED);
        else if (!boost && speed.hasModifier(SPEED)) speed.removeModifier(SPEED_ID);
        if (!active) return;

        var level = player.serverLevel();
        ItemStack helmet = player.getItemBySlot(EquipmentSlot.HEAD);
        if (helmet.is(ModContent.GRAVITY_HELMET) && player.tickCount % 20 == 0) {
            var current = player.getEffect(MobEffects.NIGHT_VISION);
            if (current == null || !current.isInfiniteDuration() && current.getDuration() <= 220) {
                player.addEffect(new MobEffectInstance(MobEffects.NIGHT_VISION, 240, 0, true, false, false));
            }
            if (player.isShiftKeyDown() && GravityEnergy.spend(player, helmet, 5)) {
                for (LivingEntity enemy : level.getEntitiesOfClass(LivingEntity.class, player.getBoundingBox().inflate(12),
                        target -> target instanceof Enemy && target.isAlive() && !player.isAlliedTo(target)
                                && target.distanceToSqr(player) <= 144)) {
                    enemy.addEffect(new MobEffectInstance(MobEffects.GLOWING, 22, 0, true, false), player);
                }
            }
        }

        Vec3 glideInput = ((GlideInput) player).gravitytether$glideInput(player.getServer().getTickCount());
        if (glideInput != null && canGlide(player)
                && GravityEnergy.spend(player, player.getItemBySlot(EquipmentSlot.CHEST), 10)) {
            glide(player, glideInput);
            player.hurtMarked = true;
        }

        if (hasFullSet(player)) {
            var area = player.getBoundingBox().inflate(6);
            for (ItemEntity drop : level.getEntitiesOfClass(ItemEntity.class, area,
                    item -> !item.hasPickUpDelay() && item.distanceToSqr(player) <= 36)) {
                GravityMechanics.pull(drop, player.position().add(0, 0.3, 0).subtract(drop.position()), 0.28, 0.8);
            }
            for (ExperienceOrb orb : level.getEntitiesOfClass(ExperienceOrb.class, area,
                    entity -> entity.distanceToSqr(player) <= 36)) {
                GravityMechanics.pull(orb, player.position().add(0, 0.3, 0).subtract(orb.position()), 0.28, 0.8);
            }
        }
    }

    public static boolean canGlide(Player player) {
        ItemStack chest = player.getItemBySlot(EquipmentSlot.CHEST);
        return player.isAlive() && !player.isSpectator() && !player.onGround()
                && !player.isPassenger() && !player.isInWaterOrBubble() && !player.onClimbable()
                && !player.isFallFlying() && !player.getAbilities().flying && player.getDeltaMovement().y < 0
                && !GravityMechanics.isHarpoonPulling(player)
                && chest.is(ModContent.GRAVITY_CHESTPLATE) && hoverEnabled(chest)
                && GravityEnergy.canSpend(player, chest, 10);
    }

    public static void glide(Player player, Vec3 input) {
        var velocity = player.getDeltaMovement();
        Vec3 horizontal = velocity.multiply(1, 0, 1);
        if (input.lengthSqr() > 0) {
            Vec3 desired = input.normalize().yRot(-player.getYRot() * Mth.DEG_TO_RAD);
            Vec3 heading = desired;
            if (horizontal.lengthSqr() > 1.0E-6) {
                double turn = Mth.atan2(horizontal.cross(desired).y, horizontal.dot(desired));
                heading = horizontal.normalize().yRot((float) Mth.clamp(turn, -0.45, 0.45));
            }
            // На обычном блоке наземное ускорение уравновешивается трением около 0,546 за тик.
            double runningSpeed = player.getAttributeValue(Attributes.MOVEMENT_SPEED) / (1 - 0.546);
            horizontal = heading.scale(Math.max(runningSpeed, horizontal.length()));
        }
        player.setDeltaMovement(horizontal.x, Mth.clamp(velocity.y * 0.55, -0.12, -0.06), horizontal.z);
        player.fallDistance = 0;
    }

    public static float absorb(Player player, DamageSource source, float damage) {
        ItemStack chest = player.getItemBySlot(EquipmentSlot.CHEST);
        if (damage <= 0 || !chest.is(ModContent.GRAVITY_CHESTPLATE)
                || !GravityEnergy.spend(player, chest, 40)) return damage;
        if (damage >= 8 && source.getEntity() instanceof LivingEntity attacker && attacker != player) {
            var away = attacker.position().subtract(player.position()).multiply(1, 0, 1).normalize();
            attacker.push(away.x * 1.15, 0.35, away.z * 1.15);
            attacker.hurtMarked = true;
        }
        return damage * 0.5F;
    }
}
