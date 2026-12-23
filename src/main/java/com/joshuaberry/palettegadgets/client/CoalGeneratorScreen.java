package com.joshuaberry.palettegadgets.client;

import com.joshuaberry.palettegadgets.Config;
import com.joshuaberry.palettegadgets.PaletteGadgets;
import com.joshuaberry.palettegadgets.generator.CoalGeneratorBlockEntity;
import com.joshuaberry.palettegadgets.generator.CoalGeneratorMenu;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Inventory;

/** Draws the generator's menu. */
public class CoalGeneratorScreen extends AbstractContainerScreen<CoalGeneratorMenu> {
    private static final ResourceLocation BACKGROUND =
            ResourceLocation.fromNamespaceAndPath(PaletteGadgets.MOD_ID, "textures/gui/coal_generator.png");
    private static final ResourceLocation FLAME = ResourceLocation.withDefaultNamespace("container/furnace/lit_progress");
    private static final int FLAME_SIZE = 14;

    // The inside of the power bar, relative to the window. Must match the background texture.
    private static final int BAR_X = 149;
    private static final int BAR_Y = 18;
    private static final int BAR_WIDTH = 14;
    private static final int BAR_HEIGHT = 50;

    public CoalGeneratorScreen(CoalGeneratorMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
    }

    @Override
    protected void renderBg(GuiGraphics graphics, float partialTick, int mouseX, int mouseY) {
        graphics.blit(BACKGROUND, leftPos, topPos, 0, 0, imageWidth, imageHeight);

        int flame = Mth.ceil(menu.burnProgress() * FLAME_SIZE);
        if (flame > 0) {
            // Draws only the bottom part of the flame, so it shrinks as the fuel burns.
            graphics.blitSprite(FLAME, FLAME_SIZE, FLAME_SIZE, 0, FLAME_SIZE - flame,
                    leftPos + 45, topPos + 27 + FLAME_SIZE - flame, FLAME_SIZE, flame);
        }

        int filled = Math.round((float) BAR_HEIGHT * menu.energy() / CoalGeneratorBlockEntity.CAPACITY);
        int bottom = topPos + BAR_Y + BAR_HEIGHT;
        graphics.fillGradient(leftPos + BAR_X, bottom - filled, leftPos + BAR_X + BAR_WIDTH, bottom, 0xFFFF5040, 0xFFA01810);
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        super.render(graphics, mouseX, mouseY, partialTick);
        renderTooltip(graphics, mouseX, mouseY);
        if (isHovering(BAR_X, BAR_Y, BAR_WIDTH, BAR_HEIGHT, mouseX, mouseY)) {
            graphics.renderTooltip(font, Component.translatable("tooltip.palettegadgets.power",
                    String.format("%,d", menu.energy()), String.format("%,d", CoalGeneratorBlockEntity.CAPACITY)), mouseX, mouseY);
        } else if (hoveredSlot != null && !hoveredSlot.hasItem() && hoveredSlot.index < 2 && menu.getCarried().isEmpty()) {
            graphics.renderTooltip(font, hoveredSlot.index == 0
                    ? Component.translatable("screen.palettegadgets.generator.fuel", Config.generatorOutput())
                    : Component.translatable("screen.palettegadgets.generator.charge"), mouseX, mouseY);
        }
    }
}
