package com.gravitytether.item;

import java.util.List;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;

public class GravityEnergyItem extends Item {
    public GravityEnergyItem(Properties properties) {
        super(properties);
    }

    @Override
    public boolean isBarVisible(ItemStack stack) {
        return true;
    }

    @Override
    public int getBarWidth(ItemStack stack) {
        return GravityEnergy.barWidth(stack);
    }

    @Override
    public int getBarColor(ItemStack stack) {
        return GravityEnergy.COLOR;
    }

    @Override
    public void appendHoverText(ItemStack stack, Level level, List<Component> tooltip, TooltipFlag flag) {
        super.appendHoverText(stack, level, tooltip, flag);
        GravityTooltips.append(stack, tooltip);
        tooltip.add(GravityEnergy.tooltip(stack));
    }
}
