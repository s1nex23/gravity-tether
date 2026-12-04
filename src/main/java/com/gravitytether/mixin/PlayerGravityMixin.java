package com.gravitytether.mixin;

import com.gravitytether.mechanic.GravityArmor;
import com.gravitytether.mechanic.GravityMechanics;
import com.gravitytether.registry.ModContent;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Player.class)
public abstract class PlayerGravityMixin implements GravityArmor.GlideInput, GravityMechanics.PullState {
    @Unique private int gravitytether$glideUntil = -1;
    @Unique private Vec3 gravitytether$glideInput = Vec3.ZERO;
    @Unique private Level gravitytether$glideLevel;
    @Unique private int gravitytether$pullUntil = -1;
    @Unique private Level gravitytether$pullLevel;
    @Unique private Vec3 gravitytether$pullPoint;

    @Override public void gravitytether$refreshPull(Vec3 point) {
        Player player = (Player) (Object) this;
        gravitytether$pullPoint = point;
        gravitytether$pullUntil = player.tickCount + (player.level().isClientSide ? 5 : 1);
        gravitytether$pullLevel = player.level();
    }

    @Override public boolean gravitytether$isPulling() {
        Player player = (Player) (Object) this;
        return gravitytether$pullPoint != null && player.level() == gravitytether$pullLevel && player.tickCount <= gravitytether$pullUntil
                && !player.isShiftKeyDown();
    }

    @Override public Vec3 gravitytether$pullPoint() {
        return gravitytether$isPulling() ? gravitytether$pullPoint : null;
    }

    @Override public void gravitytether$refreshGlide(int until, Vec3 input) {
        gravitytether$glideUntil = until;
        gravitytether$glideInput = input;
        gravitytether$glideLevel = ((Player) (Object) this).level();
    }

    @Override public Vec3 gravitytether$glideInput(int tick) {
        return tick <= gravitytether$glideUntil && ((Player) (Object) this).level() == gravitytether$glideLevel
                ? gravitytether$glideInput : null;
    }

    @ModifyVariable(method = "actuallyHurt", at = @At("HEAD"), argsOnly = true)
    private float gravitytether$absorb(float damage, DamageSource source) {
        return GravityArmor.absorb((Player) (Object) this, source, damage);
    }

    @Inject(method = "attack", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/player/Player;crit(Lnet/minecraft/world/entity/Entity;)V"))
    private void gravitytether$levitateOnCriticalHit(Entity target, CallbackInfo info) {
        Player player = (Player) (Object) this;
        if (!player.level().isClientSide && player.getMainHandItem().is(ModContent.GRAVITY_SWORD)
                && target instanceof LivingEntity living && living.isAlive()) {
            living.addEffect(new MobEffectInstance(MobEffects.LEVITATION, 30), player);
        }
    }
}
