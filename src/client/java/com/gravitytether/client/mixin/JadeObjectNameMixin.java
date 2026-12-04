package com.gravitytether.client.mixin;

import com.gravitytether.item.GravityWellBlock;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

@Pseudo
@Mixin(targets = "snownee.jade.addon.core.ObjectNameProvider", remap = false)
abstract class JadeObjectNameMixin {
    @ModifyVariable(
            method = "appendTooltip(Lsnownee/jade/api/ITooltip;Lsnownee/jade/api/BlockAccessor;Lsnownee/jade/api/config/IPluginConfig;)V",
            at = @At("STORE"), ordinal = 0, remap = false, require = 0)
    private Component gravitytether$appendWellMode(Component name) {
        Minecraft client = Minecraft.getInstance();
        if (name != null && client.level != null && client.hitResult instanceof BlockHitResult hit
                && hit.getType() == HitResult.Type.BLOCK) {
            var state = client.level.getBlockState(hit.getBlockPos());
            if (state.getBlock() instanceof GravityWellBlock) {
                return name.copy().append(" / ").append(state.getValue(GravityWellBlock.MODE).label());
            }
        }
        return name;
    }
}
