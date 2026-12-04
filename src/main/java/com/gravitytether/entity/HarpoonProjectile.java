package com.gravitytether.entity;

import com.gravitytether.mechanic.GravityMechanics;
import com.gravitytether.mechanic.TetherAnchor;
import com.gravitytether.registry.ModContent;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.projectile.ThrowableItemProjectile;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;

public final class HarpoonProjectile extends ThrowableItemProjectile {
    private boolean linkMode;
    private InteractionHand hand = InteractionHand.MAIN_HAND;

    public HarpoonProjectile(EntityType<? extends HarpoonProjectile> type, Level level) {
        super(type, level);
    }

    public HarpoonProjectile(ServerLevel level, ServerPlayer owner, boolean linkMode, InteractionHand hand) {
        super(GravityProjectiles.HARPOON, owner, level);
        this.linkMode = linkMode;
        this.hand = hand;
    }

    @Override
    protected Item getDefaultItem() {
        return ModContent.TETHER_ANCHOR;
    }

    @Override
    protected float getGravity() {
        return 0;
    }

    @Override
    protected boolean canHitEntity(Entity entity) {
        return entity instanceof Mob && super.canHitEntity(entity);
    }

    @Override
    protected void onHit(HitResult hit) {
        super.onHit(hit);
        if (level() instanceof ServerLevel world) {
            if (getOwner() instanceof ServerPlayer player && player.isAlive() && player.serverLevel() == world) {
                if (hit instanceof BlockHitResult block) {
                    GravityMechanics.hit(player, TetherAnchor.block(world, block), linkMode, hand);
                } else if (hit instanceof EntityHitResult entity && entity.getEntity() instanceof Mob mob) {
                    GravityMechanics.hit(player, TetherAnchor.entity(mob), linkMode, hand);
                }
            }
            discard();
        }
    }

    @Override
    public void tick() {
        super.tick();
        if (!level().isClientSide && (tickCount >= 28 || getOwner() == null)) {
            discard();
        }
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putBoolean("LinkMode", linkMode);
        tag.putBoolean("OffHand", hand == InteractionHand.OFF_HAND);
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        linkMode = tag.getBoolean("LinkMode");
        hand = tag.getBoolean("OffHand") ? InteractionHand.OFF_HAND : InteractionHand.MAIN_HAND;
    }
}
