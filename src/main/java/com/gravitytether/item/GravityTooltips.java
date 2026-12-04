package com.gravitytether.item;

import java.util.List;
import java.util.function.BooleanSupplier;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

public final class GravityTooltips {
    private static BooleanSupplier shiftDown = () -> false;

    private GravityTooltips() {}

    public static void setShiftCheck(BooleanSupplier check) {
        shiftDown = check;
    }

    public static boolean showingDetails() {
        return shiftDown.getAsBoolean();
    }

    public static void append(ItemStack stack, List<Component> tooltip) {
        String key = stack.getDescriptionId() + ".tooltip";
        tooltip.add(Component.translatable(key).withStyle(ChatFormatting.AQUA));
        tooltip.add(showingDetails()
                ? Component.translatable(key + ".details").withStyle(ChatFormatting.GOLD)
                : Component.translatable("tooltip.gravitytether.shift").withStyle(ChatFormatting.GRAY));
    }
}

