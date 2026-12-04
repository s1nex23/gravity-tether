package com.gravitytether.client.mixin;

import com.gravitytether.client.GravityGunInput;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(EntityRenderer.class)
abstract class EntityRendererMixin {
    @Inject(method = "getRenderOffset", at = @At("HEAD"), cancellable = true)
    private void gravitytether$offsetHeldBlock(Entity entity, float partialTick, CallbackInfoReturnable<Vec3> callback) {
        if (GravityGunInput.predictsPosition(entity)) {
            callback.setReturnValue(GravityGunInput.renderOffset(entity, partialTick));
        }
    }

    @Inject(method = "shouldRender", at = @At("HEAD"), cancellable = true)
    private void gravitytether$renderHeldBlock(Entity entity, Frustum frustum, double cameraX,
                                               double cameraY, double cameraZ, CallbackInfoReturnable<Boolean> callback) {
        // Серверная позиция может ещё находиться за пределами кадра после поворота камеры.
        if (GravityGunInput.predictsPosition(entity)) callback.setReturnValue(true);
    }
}
