package com.gravitytether.mechanic;

import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

public sealed interface TetherAnchor permits TetherAnchor.BlockAnchor, TetherAnchor.EntityAnchor {
    Vec3 resolve(ServerLevel world);

    default LivingEntity living(ServerLevel world) {
        return null;
    }

    default boolean sameTarget(TetherAnchor other) {
        return equals(other);
    }

    static TetherAnchor block(ServerLevel world, BlockHitResult hit) {
        BlockPos pos = hit.getBlockPos().immutable();
        return new BlockAnchor(pos, world.getBlockState(pos).getBlock(), hit.getLocation(), hit.getDirection());
    }

    static TetherAnchor entity(LivingEntity target) {
        return new EntityAnchor(target.getUUID());
    }

    record BlockAnchor(BlockPos pos, Block block, Vec3 point, Direction face) implements TetherAnchor {
        @Override
        public Vec3 resolve(ServerLevel world) {
            return world.hasChunkAt(pos) && world.getBlockState(pos).is(block)
                    && !world.getBlockState(pos).getCollisionShape(world, pos).isEmpty() ? point : null;
        }

        @Override
        public boolean sameTarget(TetherAnchor other) {
            return other instanceof BlockAnchor anchor && pos.equals(anchor.pos);
        }
    }

    record EntityAnchor(UUID id) implements TetherAnchor {
        @Override
        public Vec3 resolve(ServerLevel world) {
            LivingEntity target = living(world);
            return target == null ? null : target.position().add(0, target.getBbHeight() * 0.55, 0);
        }

        @Override
        public LivingEntity living(ServerLevel world) {
            Entity target = world.getEntity(id);
            return target instanceof LivingEntity living && living.isAlive() ? living : null;
        }
    }
}
