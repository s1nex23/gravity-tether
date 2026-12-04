package com.gravitytether.entity;

import com.gravitytether.mechanic.GravityWellManager;
import com.gravitytether.registry.ModContent;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.projectile.ThrowableItemProjectile;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

public final class GravityGrenadeProjectile extends ThrowableItemProjectile {
    private boolean singularity;
    private int age;

    public GravityGrenadeProjectile(EntityType<? extends GravityGrenadeProjectile> type, Level level) {
        super(type, level);
    }

    public GravityGrenadeProjectile(ServerLevel world, ServerPlayer player, boolean singularity) {
        super(GravityProjectiles.GRENADE, player, world);
        this.singularity = singularity;
    }

    @Override
    protected Item getDefaultItem() {
        return ModContent.GRAVITY_GRENADE;
    }

    @Override
    protected void onHit(HitResult hit) {
        super.onHit(hit);
        if (level() instanceof ServerLevel world && singularity) {
            Vec3 center = hit.getLocation().lerp(position(), 0.02);
            GravityWellManager.placeMini(world, center);
            discard();
        } else {
            setPos(hit.getLocation());
            setDeltaMovement(Vec3.ZERO);
            setNoGravity(true);
            hasImpulse = true;
        }
    }

    @Override
    public void tick() {
        super.tick();
        if (!(level() instanceof ServerLevel world) || isRemoved()) return;
        ++age;
        if (singularity) {
            if (age >= 200) discard();
            return;
        }
        if (age < 30) return;

        Vec3 center = position();
        AABB area = new AABB(center, center).inflate(6);
        for (Mob mob : world.getEntitiesOfClass(Mob.class, area,
                target -> target.isAlive() && target.distanceToSqr(center) <= 36)) {
            Vec3 velocity = mob.getDeltaMovement();
            mob.setDeltaMovement(velocity.x, Math.max(velocity.y, 2.2), velocity.z);
            mob.hurtMarked = true;
        }
        world.sendParticles(ParticleTypes.EXPLOSION, center.x, center.y, center.z, 8, 1, 0.5, 1, 0);
        world.sendParticles(ParticleTypes.SOUL_FIRE_FLAME, center.x, center.y, center.z, 64, 1.2, 0.5, 1.2, 0.2);
        world.playSound(null, center.x, center.y, center.z, SoundEvents.GENERIC_EXPLODE,
                SoundSource.PLAYERS, 0.9F, 1.3F);
        discard();
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putBoolean("Singularity", singularity);
        tag.putInt("Age", age);
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        singularity = tag.getBoolean("Singularity");
        age = tag.getInt("Age");
    }
}
