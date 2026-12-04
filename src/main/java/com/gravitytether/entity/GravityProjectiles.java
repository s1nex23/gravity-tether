package com.gravitytether.entity;

import com.gravitytether.GravityTether;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;

public final class GravityProjectiles {
    public static final EntityType<HarpoonProjectile> HARPOON = register(
            "harpoon_projectile", HarpoonProjectile::new);
    public static final EntityType<WellBeaconProjectile> WELL_BEACON = register(
            "gravity_well_beacon", WellBeaconProjectile::new);

    public static final EntityType<GravityGrenadeProjectile> GRENADE = register(
            "gravity_grenade", GravityGrenadeProjectile::new);

    private GravityProjectiles() {}

    private static <T extends Entity> EntityType<T> register(String path, EntityType.EntityFactory<T> factory) {
        ResourceLocation id = GravityTether.id(path);
        return Registry.register(BuiltInRegistries.ENTITY_TYPE, id,
                EntityType.Builder.of(factory, MobCategory.MISC).sized(0.25F, 0.25F)
                        .clientTrackingRange(8).updateInterval(2).build(id.toString()));
    }

    public static void initialize() {}
}
