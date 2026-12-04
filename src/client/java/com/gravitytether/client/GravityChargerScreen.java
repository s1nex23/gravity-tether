package com.gravitytether.client;

import com.gravitytether.item.GravityChargerEntity;
import com.gravitytether.item.GravityChargerMenu;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Inventory;

public final class GravityChargerScreen extends AbstractContainerScreen<GravityChargerMenu> {
    private int previousEnergy;
    private int currentEnergy;

    public GravityChargerScreen(GravityChargerMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
    }

    @Override
    protected void containerTick() {
        previousEnergy = currentEnergy;
        currentEnergy = menu.energy();
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        renderBackground(graphics);
        super.render(graphics, mouseX, mouseY, partialTick);
        renderTooltip(graphics, mouseX, mouseY);
        if (isHovering(11, 24, 16, 44, mouseX, mouseY)) {
            graphics.renderTooltip(font, Component.translatable("gui.gravitytether.charger.energy",
                    menu.energy(), GravityChargerEntity.CAPACITY), mouseX, mouseY);
        }
    }

    @Override
    protected void renderBg(GuiGraphics graphics, float partialTick, int mouseX, int mouseY) {
        graphics.fill(leftPos, topPos, leftPos + imageWidth, topPos + imageHeight, 0xffc6c6c6);
        graphics.renderOutline(leftPos, topPos, imageWidth, imageHeight, 0xff474747);
        for (var slot : menu.slots) {
            recess(graphics, leftPos + slot.x - 1, topPos + slot.y - 1, 18, 18, 0xff8b8b8b);
        }

        int x = leftPos + 11;
        int y = topPos + 24;
        recess(graphics, x, y, 16, 44, 0xff142327);
        float energy = Mth.lerp(partialTick, (float) previousEnergy, currentEnergy);
        int segments = Mth.clamp(Mth.ceil(14 * energy / GravityChargerEntity.CAPACITY), 0, 14);
        for (int i = 0; i < 14; i++) {
            int bottom = y + 43 - 3 * i;
            int color = i < segments
                    ? 0xff000000 | Mth.lerpInt(i / 13f, 35, 101) << 16
                            | Mth.lerpInt(i / 13f, 110, 255) << 8 | Mth.lerpInt(i / 13f, 101, 234)
                    : 0xff263a3e;
            graphics.fill(x + 2, bottom - 2, x + 14, bottom, color);
        }

        int arrowX = leftPos + 84;
        int arrowY = topPos + 50;
        int arrow = energy > 0 ? 0xff007e72 : 0xff60686a;
        graphics.fill(arrowX, arrowY - 1, arrowX + 16, arrowY + 2, arrow);
        for (int i = 0; i < 6; i++) {
            graphics.fill(arrowX + 15 + i, arrowY - 5 + i, arrowX + 16 + i, arrowY + 6 - i, arrow);
        }
    }

    private static void recess(GuiGraphics graphics, int x, int y, int width, int height, int background) {
        graphics.fill(x, y, x + width, y + height, 0xfff5f5f5);
        graphics.fill(x, y, x + width - 1, y + height - 1, 0xff414141);
        graphics.fill(x + 1, y + 1, x + width - 1, y + height - 1, background);
    }

    @Override
    protected void renderLabels(GuiGraphics graphics, int mouseX, int mouseY) {
        super.renderLabels(graphics, mouseX, mouseY);
        drawSlotLabel(graphics, "fuel", 63);
        drawSlotLabel(graphics, "tool", 128);
    }

    private void drawSlotLabel(GuiGraphics graphics, String slot, int center) {
        Component label = Component.translatable("gui.gravitytether.charger." + slot);
        graphics.drawString(font, label, center - font.width(label) / 2, 28, 0x404040, false);
    }
}
