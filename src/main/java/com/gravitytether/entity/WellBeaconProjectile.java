package com.gravitytether.entity;

import com.gravitytether.mechanic.GravityWellManager;
import com.gravitytether.registry.ModContent;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.projectile.ThrowableItemProjectile;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.HitResult;

public final class WellBeaconProjectile extends ThrowableItemProjectile {
    private boolean lift;

    public WellBeaconProjectile(EntityType<? extends WellBeaconProjectile> type, Level level) {
        super(type, level);
    }

    public WellBeaconProjectile(ServerLevel level, ServerPlayer owner, boolean lift) {
        super(GravityProjectiles.WELL_BEACON, owner, level);
        this.lift = lift;
    }

    @Override
    protected Item getDefaultItem() {
        return ModContent.GRAVITY_CORE;
    }

    @Override
    protected void onHit(HitResult hit) {
        super.onHit(hit);
        if (level() instanceof ServerLevel world) {
            GravityWellManager.place(world, hit.getLocation(), lift);
            discard();
        }
    }

    @Override
    public void tick() {
        super.tick();
        if (level() instanceof ServerLevel world && isAlive() && tickCount >= 70) {
            GravityWellManager.place(world, position(), lift);
            discard();
        }
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putBoolean("Lift", lift);
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        lift = tag.getBoolean("Lift");
    }
}
