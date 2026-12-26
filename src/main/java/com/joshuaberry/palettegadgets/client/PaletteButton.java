package com.joshuaberry.palettegadgets.client;

import java.util.List;
import java.util.function.Consumer;
import java.util.function.Supplier;

import org.lwjgl.glfw.GLFW;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.input.InputWithModifiers;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.input.MouseButtonInfo;
import net.minecraft.network.chat.Component;

/** Chooses one of the saved palettes by name. Left-click goes back, right-click goes forward, like {@link OptionButton}. */
class PaletteButton extends AbstractButton {
    private final String key;
    private final Supplier<List<String>> names;
    private final Consumer<String> onChange;
    private String name = "";

    /** @param key translation key of the label, which is given the palette's name */
    PaletteButton(int x, int y, int width, String key, Supplier<List<String>> names, Consumer<String> onChange) {
        super(x, y, width, 16, Component.empty());
        this.key = key;
        this.names = names;
        this.onChange = onChange;
        setTooltip(Tooltip.create(Component.translatable(key + ".tooltip")));
    }

    /** Changes what the button shows without calling onChange. */
    void show(String newName) {
        name = newName;
        List<String> known = names.get();
        active = !known.isEmpty();
        Component shown = known.contains(newName) ? Component.literal(newName) : Component.translatable("screen.palettegadgets.palette.none");
        setMessage(Component.translatable(key, shown));
    }

    private void step(int by) {
        List<String> known = names.get();
        int index = known.indexOf(name); // -1 if none is chosen, and then either button gives a sensible first choice
        String next = known.get(index < 0 ? 0 : Math.floorMod(index + by, known.size()));
        show(next);
        onChange.accept(next);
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

    @Override
    protected void extractContents(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        graphics.fill(getX(), getY(), getX() + width, getY() + height, active && isHoveredOrFocused() ? 0xE0484C58 : 0xC0202228);
        graphics.outline(getX(), getY(), width, height, 0xFF6A6E78);
        // Scrolls if the name is too long to fit.
        extractScrollingStringOverContents(graphics.textRendererForWidget(this, GuiGraphicsExtractor.HoveredTextEffects.NONE), getMessage(), 3);
    }

    @Override
    protected void updateWidgetNarration(NarrationElementOutput output) {
        defaultButtonNarrationText(output);
    }
}
