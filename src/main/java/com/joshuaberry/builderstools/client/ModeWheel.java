package com.joshuaberry.builderstools.client;

import java.util.function.Consumer;

import org.lwjgl.glfw.GLFW;

import com.joshuaberry.builderstools.area.BuildMode;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.narration.NarratedElementType;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.gui.navigation.CommonInputs;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;

/**
 * Picks the building mode. Clicking a slice picks it directly. In the middle, left-click goes to the previous mode and
 * right-click to the next, like the other options; scrolling anywhere on the wheel does the same.
 */
class ModeWheel extends AbstractWidget {
    private static final BuildMode[] MODES = BuildMode.values();
    private static final double SLICE = 1.0 / MODES.length;

    private final int centerX;
    private final int centerY;
    private final Consumer<BuildMode> onChange;
    private BuildMode mode;
    private BuildMode described;

    ModeWheel(int centerX, int centerY, BuildMode mode, Consumer<BuildMode> onChange) {
        super(centerX - Wheel.OUTER, centerY - Wheel.OUTER, Wheel.OUTER * 2, Wheel.OUTER * 2, CommonComponents.EMPTY);
        this.centerX = centerX;
        this.centerY = centerY;
        this.onChange = onChange;
        show(mode);
    }

    private void show(BuildMode newMode) {
        mode = newMode;
        setMessage(CommonComponents.optionNameValue(Component.translatable("screen.builderstools.mode"), newMode.displayName()));
    }

    private void choose(BuildMode newMode) {
        if (newMode != mode) {
            show(newMode);
            onChange.accept(newMode);
        }
    }

    private void step(int by) {
        choose(MODES[Math.floorMod(mode.ordinal() + by, MODES.length)]);
    }

    private boolean isInHub(double mouseX, double mouseY) {
        return Math.hypot(mouseX - centerX, mouseY - centerY) < Wheel.INNER;
    }

    /** The mode whose slice is at this point; in the middle, the current one. The first slice is centred on the top. */
    private BuildMode modeAt(double mouseX, double mouseY) {
        if (isInHub(mouseX, mouseY)) {
            return mode;
        }
        double turn = Wheel.turnAt(mouseX - centerX, mouseY - centerY);
        return MODES[(int) ((turn + SLICE / 2) / SLICE) % MODES.length];
    }

    // These two make the widget round. The first is used for clicks, the second for everything else, such as scrolling.
    @Override
    protected boolean clicked(double mouseX, double mouseY) {
        return active && isMouseOver(mouseX, mouseY);
    }

    @Override
    public boolean isMouseOver(double mouseX, double mouseY) {
        return visible && Math.hypot(mouseX - centerX, mouseY - centerY) < Wheel.OUTER;
    }

    @Override
    protected boolean isValidClickButton(int button) {
        return button == GLFW.GLFW_MOUSE_BUTTON_LEFT || button == GLFW.GLFW_MOUSE_BUTTON_RIGHT;
    }

    @Override
    public void onClick(double mouseX, double mouseY, int button) {
        if (isInHub(mouseX, mouseY)) {
            step(button == GLFW.GLFW_MOUSE_BUTTON_LEFT ? -1 : 1);
        } else {
            choose(modeAt(mouseX, mouseY));
        }
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        if (scrollY == 0) {
            return false;
        }
        step(scrollY > 0 ? -1 : 1); // scrolling down goes forward, as in a list
        return true;
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (CommonInputs.selected(keyCode)) { // Enter or Space
            step(1);
            return true;
        }
        return false;
    }

    @Override
    protected void renderWidget(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        boolean over = isMouseOver(mouseX, mouseY);
        // Only the slices have a tooltip. The mouse starts in the middle, so one there would always be in the way.
        BuildMode hovered = over && !isInHub(mouseX, mouseY) ? modeAt(mouseX, mouseY) : null;
        if (hovered != described) {
            described = hovered;
            setTooltip(hovered == null ? null : Tooltip.create(hovered.displayName().copy().append("\n").append(hovered.description())));
        }

        double gap = 0.003;
        for (BuildMode each : MODES) {
            double middle = each.ordinal() * SLICE;
            int color = each == mode ? 0xE02C9A48 : each == hovered ? 0xE0585C68 : 0xD8202228;
            Wheel.drawSlice(graphics, centerX, centerY, middle - SLICE / 2 + gap, middle + SLICE / 2 - gap, Wheel.INNER + 2, Wheel.OUTER, color);
            IconButton.drawIcon(graphics, each.getSerializedName(),
                    (int) Math.round(centerX + Wheel.x(middle, Wheel.MIDDLE)) - 8, (int) Math.round(centerY + Wheel.y(middle, Wheel.MIDDLE)) - 8, 1);
        }

        Wheel.drawSlice(graphics, centerX, centerY, 0, 1, 0, Wheel.INNER,
                isFocused() || over && isInHub(mouseX, mouseY) ? 0xE0484C58 : 0xE0202228);
        graphics.pose().pushPose();
        graphics.pose().translate(centerX, centerY, 0);
        graphics.pose().scale(2, 2, 1);
        IconButton.drawIcon(graphics, mode.getSerializedName(), -8, -8, 1);
        graphics.pose().popPose();
    }

    @Override
    protected void updateWidgetNarration(NarrationElementOutput output) {
        output.add(NarratedElementType.TITLE, createNarrationMessage());
    }
}
