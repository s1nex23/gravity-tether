package com.gravitytether.client.mixin;

import com.gravitytether.client.GravityGunInput;
import com.gravitytether.client.GravityTetherClient;
import com.gravitytether.mechanic.GravityMechanics;
import com.gravitytether.item.GravitySwordItem;
import com.gravitytether.registry.ModContent;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.networking.v1.PacketByteBufs;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Minecraft.class)
abstract class MinecraftMixin {
    @Unique private boolean gravitytether$swordModeUsed;
    @Unique private boolean gravitytether$harpoonReleased;

    @Inject(method = "startAttack", at = @At("HEAD"), cancellable = true)
    private void gravitytether$fireGravityGun(CallbackInfoReturnable<Boolean> callback) {
        if (GravityGunInput.attack((Minecraft) (Object) this)) callback.setReturnValue(false);
    }

    @Inject(method = "startUseItem", at = @At("HEAD"), cancellable = true)
    private void gravitytether$switchSwordMode(CallbackInfo callback) {
        Minecraft client = (Minecraft) (Object) this;
        if (gravitytether$swordModeUsed || gravitytether$harpoonReleased) {
            callback.cancel();
            return;
        }
        if (!Screen.hasControlDown() || client.player == null || client.player.isSpectator()
                || client.player.isUsingItem() || !ClientPlayNetworking.canSend(GravitySwordItem.MODE_INPUT)) return;
        boolean main = client.player.getMainHandItem().is(ModContent.GRAVITY_SWORD);
        boolean off = client.player.getOffhandItem().is(ModContent.GRAVITY_SWORD);
        if (!main && !off) return;

        var buffer = PacketByteBufs.create();
        buffer.writeBoolean(!main);
        ClientPlayNetworking.send(GravitySwordItem.MODE_INPUT, buffer);
        gravitytether$swordModeUsed = true;
        callback.cancel();
    }

    @Inject(method = "handleKeybinds", at = @At("HEAD"))
    private void gravitytether$clearSwordModeLatch(CallbackInfo callback) {
        Minecraft client = (Minecraft) (Object) this;
        if (!client.options.keyUse.isDown()) {
            gravitytether$swordModeUsed = false;
            gravitytether$harpoonReleased = false;
        }
        if (client.player != null && GravityMechanics.isHarpoonPulling(client.player)
                && client.options.keyUse.consumeClick() && GravityTetherClient.releaseHarpoon(client.player)) {
            gravitytether$harpoonReleased = true;
        }
    }
}
