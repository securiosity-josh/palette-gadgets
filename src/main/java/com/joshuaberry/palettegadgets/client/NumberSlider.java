package com.joshuaberry.palettegadgets.client;

import java.util.function.IntConsumer;

import org.lwjgl.glfw.GLFW;

import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;

/** Picks a whole number, by dragging, scrolling or the arrow keys. */
class NumberSlider extends AbstractSliderButton {
    private final IntConsumer onChange;
    private final int min;
    private final int step;
    private int max;
    private String label;
    private int number;

    /**
     * @param step  the distance between choices, counted from min
     * @param label translation key, given the number twice so it can say "5x5"
     */
    NumberSlider(int x, int y, int width, int height, int min, int max, int step, int number, String label, IntConsumer onChange) {
        super(x, y, width, height, CommonComponents.EMPTY, 0);
        this.min = min;
        this.step = step;
        this.label = label;
        this.onChange = onChange;
        show(number, max);
    }

    /** Changes the number and limit without calling onChange. */
    void show(int newNumber, int newMax) {
        max = newMax;
        number = newNumber;
        value = toPosition(newNumber);
        updateMessage();
    }

    void setLabel(String label) {
        this.label = label;
        updateMessage();
    }

    /** Minecraft's sliders go from 0 to 1. */
    private double toPosition(int number) {
        return max == min ? 1 : (double) (number - min) / (max - min);
    }

    @Override
    protected void updateMessage() {
        setMessage(Component.translatable(label, number, number));
    }

    /** Called when the slider is dragged or clicked. */
    @Override
    protected void applyValue() {
        select(min + step * (int) Math.round(value * (max - min) / step));
    }

    private void select(int newNumber) {
        newNumber = Math.clamp(newNumber, min, max);
        value = toPosition(newNumber); // snap to the choices
        if (newNumber != number) { // don't send a message to the server for every pixel
            number = newNumber;
            onChange.accept(number);
        }
        updateMessage();
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        if (!active || !isMouseOver(mouseX, mouseY) || scrollY == 0) {
            return false;
        }
        select(number + (scrollY > 0 ? step : -step));
        return true;
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (keyCode == GLFW.GLFW_KEY_LEFT || keyCode == GLFW.GLFW_KEY_RIGHT) {
            select(number + (keyCode == GLFW.GLFW_KEY_RIGHT ? step : -step));
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }
}
