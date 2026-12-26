package com.joshuaberry.palettegadgets.client;

import java.util.List;
import java.util.function.Consumer;
import java.util.function.Function;

import org.lwjgl.glfw.GLFW;

import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.input.InputWithModifiers;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.input.MouseButtonInfo;
import net.minecraft.network.chat.Component;

/**
 * An icon button that steps through a list of choices. Left-click goes back, right-click goes forward, and it wraps
 * around at the ends. The first choice counts as "off"; any other is highlighted.
 */
class OptionButton<T> extends IconButton {
    /** How to show one choice. */
    record Look(String icon, Component value, Component description) {}

    private final List<T> choices;
    private final Function<T, Look> look;
    private final Consumer<T> onChange;
    private T choice;
    private Component description;

    OptionButton(int x, int y, boolean textOnRight, Component name, List<T> choices, T choice, Function<T, Look> look, Consumer<T> onChange) {
        super(x, y, textOnRight, name, look.apply(choice).icon(), () -> {});
        this.choices = choices;
        this.look = look;
        this.onChange = onChange;
        show(choice);
    }

    /** Changes what the button shows without calling onChange. */
    void show(T newChoice) {
        choice = newChoice;
        Look shown = look.apply(newChoice);
        show(shown.icon(), shown.value(), !newChoice.equals(choices.getFirst()));
        if (!shown.description().equals(description)) { // replacing the tooltip every tick would make it flicker
            description = shown.description();
            setTooltip(Tooltip.create(description));
        }
    }

    private void step(int by) {
        // floorMod rather than %, which would give -1 when going back from the first choice.
        show(choices.get(Math.floorMod(choices.indexOf(choice) + by, choices.size())));
        onChange.accept(choice);
    }

    @Override
    protected boolean isValidClickButton(MouseButtonInfo button) {
        return button.button() == GLFW.GLFW_MOUSE_BUTTON_LEFT || button.button() == GLFW.GLFW_MOUSE_BUTTON_RIGHT;
    }

    @Override
    public void onClick(MouseButtonEvent event, boolean doubleClick) {
        step(event.button() == GLFW.GLFW_MOUSE_BUTTON_LEFT ? -1 : 1);
    }

    /** Called for Enter and Space. */
    @Override
    public void onPress(InputWithModifiers input) {
        step(1);
    }
}
