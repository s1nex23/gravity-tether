package com.gravitytether.mixin;

import com.gravitytether.item.GravityEnergy;
import com.gravitytether.mechanic.GravityMechanics;
import com.gravitytether.registry.ModContent;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Entity.class)
public abstract class GravityStepMixin {
    @Shadow private Vec3 collide(Vec3 movement) { throw new AssertionError(); }

    @Unique private double gravitytether$beforeMoveY;
    @Unique private boolean gravitytether$predictedStep;

    @Inject(method = "maxUpStep", at = @At("RETURN"), cancellable = true)
    private void gravitytether$stepHeight(CallbackInfoReturnable<Float> info) {
        if (!((Object) this instanceof Player player)) return;
        float height = gravitytether$hasHarpoonStep(player) ? 1.5F : 1F;
        if (info.getReturnValue() < height && gravitytether$hasStep(player)) info.setReturnValue(height);
    }

    @Unique
    private static boolean gravitytether$hasStep(Player player) {
        var leggings = player.getItemBySlot(EquipmentSlot.LEGS);
        return player.isAlive() && !player.isSpectator() && !player.isPassenger()
                && leggings.is(ModContent.GRAVITY_LEGGINGS) && GravityEnergy.canSpend(player, leggings, 5);
    }

    @Unique
    private static boolean gravitytether$hasHarpoonStep(Player player) {
        return GravityMechanics.isHarpoonPulling(player) && gravitytether$hasStep(player);
    }

    @Redirect(method = "collide", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/Entity;onGround()Z"))
    private boolean gravitytether$allowAirborneStep(Entity entity) {
        return entity.onGround() || entity instanceof Player player && gravitytether$hasHarpoonStep(player);
    }

    @Inject(method = "move", at = @At("HEAD"))
    private void gravitytether$saveMoveHeight(MoverType type, Vec3 movement, CallbackInfo info) {
        gravitytether$predictedStep = false;
        if (!((Object) this instanceof Player player) || player.level().isClientSide) return;
        gravitytether$beforeMoveY = player.getY();
        boolean pulling = gravitytether$hasHarpoonStep(player);
        if (type == MoverType.PLAYER && (player.onGround() || pulling) && movement.y > 0.60001
                && movement.y <= (pulling ? 1.51 : 1.01) && gravitytether$hasStep(player)) {
            // Клиент уже поднялся на ступеньку. Проверяем тот же горизонтальный ход на сервере.
            gravitytether$predictedStep = collide(movement.multiply(1, 0, 1)).y > 0.60001;
        }
    }

    @Inject(method = "move", at = @At("RETURN"))
    private void gravitytether$chargeForStep(MoverType type, Vec3 movement, CallbackInfo info) {
        if ((type != MoverType.SELF && type != MoverType.PLAYER) || !((Object) this instanceof Player player)
                || player.level().isClientSide || player.isSpectator()
                || player.getY() - gravitytether$beforeMoveY <= 0.60001
                || (!gravitytether$predictedStep && player.getY() - gravitytether$beforeMoveY <= movement.y)) return;
        var leggings = player.getItemBySlot(EquipmentSlot.LEGS);
        if (leggings.is(ModContent.GRAVITY_LEGGINGS)) GravityEnergy.spend(player, leggings, 5);
    }
}

