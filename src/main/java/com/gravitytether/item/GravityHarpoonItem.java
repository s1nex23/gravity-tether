package com.gravitytether.item;

import com.gravitytether.entity.HarpoonProjectile;
import com.gravitytether.registry.ModContent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;

public final class GravityHarpoonItem extends GravityEnergyItem {
    public GravityHarpoonItem(Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (player.getCooldowns().isOnCooldown(this) || player.isSpectator() || !GravityEnergy.canSpend(player, stack, 120)) {
            return InteractionResultHolder.pass(stack);
        }
        if (level instanceof ServerLevel world && player instanceof ServerPlayer owner) {
            HarpoonProjectile shot = new HarpoonProjectile(world, owner, player.isShiftKeyDown(), hand);
            shot.shootFromRotation(player, player.getXRot(), player.getYRot(), 0, 2.4F, 0);
            if (!world.addFreshEntity(shot)) {
                return InteractionResultHolder.fail(stack);
            }
            GravityEnergy.spend(player, stack, 120);
            player.getCooldowns().addCooldown(this, 12);
            world.playSound(null, player.getX(), player.getY(), player.getZ(),
                    ModContent.HARPOON_FIRE, SoundSource.PLAYERS, 0.8F, 1.15F);
        }
        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
    }

    @Override
    public InteractionResult useOn(UseOnContext context) {
        Player player = context.getPlayer();
        return player == null ? InteractionResult.PASS : use(context.getLevel(), player, context.getHand()).getResult();
    }
}
