package com.gravitytether.item;

import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;

public class GravityArmorItem extends ArmorItem {
    public GravityArmorItem(Type type, Properties properties) {
        super(RepulsorArmorMaterial.INSTANCE, type, properties);
    }

    @Override public boolean isBarVisible(ItemStack stack) { return true; }
    @Override public int getBarWidth(ItemStack stack) { return GravityEnergy.barWidth(stack); }
    @Override public int getBarColor(ItemStack stack) { return GravityEnergy.COLOR; }

    @Override
    public void appendHoverText(ItemStack stack, Level level, List<Component> tooltip, TooltipFlag flag) {
        super.appendHoverText(stack, level, tooltip, flag);
        GravityTooltips.append(stack, tooltip);
        if (GravityTooltips.showingDetails()) {
            tooltip.add(Component.translatable("tooltip.gravitytether.armor.set").withStyle(ChatFormatting.GOLD));
        }
        tooltip.add(GravityEnergy.tooltip(stack));
    }
}

