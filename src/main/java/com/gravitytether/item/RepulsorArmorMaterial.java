package com.gravitytether.item;

import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.ArmorMaterial;
import net.minecraft.world.item.ArmorMaterials;
import net.minecraft.world.item.crafting.Ingredient;

public enum RepulsorArmorMaterial implements ArmorMaterial {
    INSTANCE;

    @Override public int getDurabilityForType(ArmorItem.Type type) { return ArmorMaterials.NETHERITE.getDurabilityForType(type); }
    @Override public int getDefenseForType(ArmorItem.Type type) { return ArmorMaterials.NETHERITE.getDefenseForType(type); }
    @Override public int getEnchantmentValue() { return ArmorMaterials.NETHERITE.getEnchantmentValue(); }
    @Override public SoundEvent getEquipSound() { return ArmorMaterials.NETHERITE.getEquipSound(); }
    @Override public Ingredient getRepairIngredient() { return ArmorMaterials.NETHERITE.getRepairIngredient(); }
    @Override public String getName() { return "gravitytether:gravity"; }
    @Override public float getToughness() { return ArmorMaterials.NETHERITE.getToughness(); }
    @Override public float getKnockbackResistance() { return ArmorMaterials.NETHERITE.getKnockbackResistance(); }
}
