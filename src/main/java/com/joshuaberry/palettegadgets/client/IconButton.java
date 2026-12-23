package com.joshuaberry.palettegadgets.client;

import com.joshuaberry.palettegadgets.PaletteGadgets;
import com.mojang.blaze3d.systems.RenderSystem;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

/** A square button with an icon, and its name and current value written beside it. */
class IconButton extends AbstractButton {
    static final int SIZE = 24;
    private static final int ON = 0xFF62E07F;
    private static final int OFF = 0xFF6A6E78;

    private final Component name;
    private final boolean textOnRight;
    private final Runnable onPress;
    private String icon;
    private Component value = CommonComponents.EMPTY;
    private boolean on;

    /** @param icon file name in textures/gui/icon, without .png */
    IconButton(int x, int y, boolean textOnRight, Component name, String icon, Runnable onPress) {
        super(x, y, SIZE, SIZE, name);
        this.name = name;
        this.textOnRight = textOnRight;
        this.icon = icon;
        this.onPress = onPress;
    }

    /** @param on whether to highlight the button */
    void show(String newIcon, Component newValue, boolean on) {
        this.icon = newIcon;
        this.value = newValue;
        this.on = on;
        setMessage(CommonComponents.optionNameValue(name, newValue)); // read out by the narrator
    }

    @Override
    public void onPress() {
        onPress.run();
    }

    @Override
    protected void renderWidget(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        graphics.fill(getX(), getY(), getX() + SIZE, getY() + SIZE, active && isHoveredOrFocused() ? 0xE0484C58 : 0xC0202228);
        graphics.renderOutline(getX(), getY(), SIZE, SIZE, on && active ? ON : OFF);
        drawIcon(graphics, icon, getX() + 4, getY() + 4, active ? 1 : 0.35F);

        Font font = Minecraft.getInstance().font;
        boolean hasValue = !value.getString().isEmpty();
        int y = getY() + (hasValue ? 3 : 8);
        drawText(graphics, font, name, y, active ? 0xFFFFFF : 0x808080);
        if (hasValue) {
            drawText(graphics, font, value, y + 10, !active ? 0x606060 : on ? 0x62E07F : 0xA0A0A0);
        }
    }

    private void drawText(GuiGraphics graphics, Font font, Component text, int y, int color) {
        int x = textOnRight ? getX() + SIZE + 4 : getX() - 4 - font.width(text);
        graphics.drawString(font, text, x, y, color);
    }

    /** Draws one of our 16x16 icons. */
    static void drawIcon(GuiGraphics graphics, String icon, int x, int y, float opacity) {
        RenderSystem.enableBlend(); // without blending, the opacity would be ignored
        graphics.setColor(1, 1, 1, opacity);
        graphics.blit(ResourceLocation.fromNamespaceAndPath(PaletteGadgets.MOD_ID, "textures/gui/icon/" + icon + ".png"),
                x, y, 0, 0, 16, 16, 16, 16);
        graphics.setColor(1, 1, 1, 1);
        RenderSystem.disableBlend();
    }

    @Override
    protected void updateWidgetNarration(NarrationElementOutput output) {
        defaultButtonNarrationText(output);
    }
}
