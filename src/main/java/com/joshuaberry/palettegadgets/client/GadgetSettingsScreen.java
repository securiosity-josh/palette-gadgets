package com.joshuaberry.palettegadgets.client;

import java.util.List;
import java.util.Optional;
import java.util.function.BiFunction;
import java.util.function.Function;

import org.lwjgl.glfw.GLFW;

import com.joshuaberry.palettegadgets.Config;
import com.joshuaberry.palettegadgets.area.FadeDirection;
import com.joshuaberry.palettegadgets.area.Gradient;
import com.joshuaberry.palettegadgets.area.RingShape;
import com.joshuaberry.palettegadgets.energy.GadgetEnergy;
import com.joshuaberry.palettegadgets.item.AnchoredGadgetItem;
import com.joshuaberry.palettegadgets.item.ArrayLayout;
import com.joshuaberry.palettegadgets.item.ArraySettings;
import com.joshuaberry.palettegadgets.item.CapturedRegion;
import com.joshuaberry.palettegadgets.item.GadgetSettings;
import com.joshuaberry.palettegadgets.item.GradientGadgetItem;
import com.joshuaberry.palettegadgets.item.GradientSettings;
import com.joshuaberry.palettegadgets.item.PaletteGadgetItem;
import com.joshuaberry.palettegadgets.item.PolarArrayGadgetItem;
import com.joshuaberry.palettegadgets.item.RingGadgetItem;
import com.joshuaberry.palettegadgets.item.RingSettings;
import com.joshuaberry.palettegadgets.network.EditPalettePayload;
import com.joshuaberry.palettegadgets.network.GadgetSettingsPayload;
import com.joshuaberry.palettegadgets.network.UndoPayload;
import com.joshuaberry.palettegadgets.palette.BlendedPicker;
import com.joshuaberry.palettegadgets.palette.Clumping;
import com.joshuaberry.palettegadgets.palette.LockedPalette;
import com.joshuaberry.palettegadgets.palette.SavedPalettes;
import com.joshuaberry.palettegadgets.palette.WeightedEntry;
import com.joshuaberry.palettegadgets.registry.ModDataComponents;
import com.mojang.blaze3d.platform.InputConstants;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.client.settings.KeyModifier;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * The menu for changing a held tool's settings. Each change is sent to the server straight away.
 *
 * <p>The layout is inspired by Building Gadgets: a wheel in the middle with icon buttons on both sides. On the
 * Texturiser Gadget the wheel shows the mix of blocks, on the Ring Gadget the ring from above, on the Polar Array Gadget all
 * the copies from above, and on the Gradient Gadget an example of the fade.
 */
public class GadgetSettingsScreen extends Screen {
    private static final int SLIDER_WIDTH = 140;
    private static final int COLUMN_DISTANCE = 68;
    private static final int BUTTON_SPACING = 30;
    private static final int MAX_SHOWN_BLOCKS = 9;
    private static final int EXAMPLE_SIZE = 29;

    private final PaletteGadgetItem item;
    private final boolean rings;
    private final boolean gradients;
    private final boolean arrays;
    private GadgetSettings settings;
    private int centerX;
    private int centerY;

    private NumberSlider thickness; // only on the Ring Gadget
    private OptionButton<Clumping> clumping; // these two are not on the Gradient Gadget
    private OptionButton<Boolean> pattern;
    private OptionButton<Boolean> fuzzy;
    private OptionButton<Boolean> connected;

    // Only on the Polar Array Gadget.
    private NumberSlider startAngle;
    private NumberSlider wallRadius;

    // Only on the Gradient Gadget, except for the points.
    private OptionButton<Boolean> points;
    private PaletteButton paletteA;
    private PaletteButton paletteB;
    private EditBox paletteName;
    private Button deletePalette;
    private SavedPalettes saved;
    private ArrayLayout drawnLayout;
    private TopView drawing;
    private final int[][] exampleColors = new int[EXAMPLE_SIZE][EXAMPLE_SIZE];

    public GadgetSettingsScreen(ItemStack tool) {
        super(tool.getHoverName());
        this.settings = GadgetSettings.of(tool);
        this.item = (PaletteGadgetItem) tool.getItem();
        this.rings = item instanceof RingGadgetItem;
        this.gradients = item instanceof GradientGadgetItem;
        this.arrays = item instanceof PolarArrayGadgetItem;
        this.saved = tool.getOrDefault(ModDataComponents.SAVED_PALETTES, SavedPalettes.EMPTY);
    }

    /** Also called when the window is resized. */
    @Override
    protected void init() {
        centerX = width / 2;
        centerY = height / 2 - 12;

        if (rings) {
            addRingSliders();
        } else if (gradients) {
            addPaletteControls();
        } else if (arrays) {
            addArraySliders();
        } else {
            addRenderableWidget(new NumberSlider(centerX - SLIDER_WIDTH / 2, centerY + 75, SLIDER_WIDTH, 16,
                    1, GadgetSettings.MAX_AREA, 1, settings.area(), "screen.palettegadgets.area", size -> change(settings.withArea(size))));
        }

        // Left: which blocks to use.
        int left = centerX - COLUMN_DISTANCE - IconButton.SIZE;
        int top = centerY - BUTTON_SPACING - IconButton.SIZE / 2;
        if (gradients) {
            addGradientButtons(left, top - BUTTON_SPACING / 2);
        } else if (arrays) {
            addArrayButtons(left, top);
        } else {
            if (rings) {
                top -= BUTTON_SPACING / 2;
                addRenderableWidget(actionButton(left, top, settings.ring().exchange(),
                        exchange -> settings.withRing(settings.ring().withExchange(exchange))));
                top += BUTTON_SPACING;
            }
            addPickingButtons(left, top);
        }

        // Right: which positions to change.
        int right = centerX + COLUMN_DISTANCE;
        top = centerY - 2 * BUTTON_SPACING - IconButton.SIZE / 2;
        fuzzy = addRenderableWidget(toggle(right, top, "fuzzy", settings.fuzzy(), GadgetSettings::withFuzzy));
        connected = addRenderableWidget(toggle(right, top + BUTTON_SPACING, "connected", settings.connected(), GadgetSettings::withConnected));
        addRenderableWidget(toggle(right, top + 2 * BUTTON_SPACING, "fluids", settings.fluids(), GadgetSettings::withFluids));
        // Not one of the gadget's settings, but this player's own, so the server doesn't need to know.
        addRenderableWidget(new OptionButton<>(right, top + 3 * BUTTON_SPACING, true, Component.translatable("screen.palettegadgets.preview"),
                List.of(false, true), ClientConfig.preview(), on -> look("preview", "", on), ClientConfig::setPreview));
        IconButton undo = addRenderableWidget(new IconButton(right, top + 4 * BUTTON_SPACING, true,
                Component.translatable("screen.palettegadgets.undo"), "undo", () -> {
                    PacketDistributor.sendToServer(new UndoPayload());
                    onClose(); // so the player can see the result
                }));
        undo.setTooltip(Tooltip.create(Component.translatable("screen.palettegadgets.undo.tooltip")));
        refresh();
    }

    private void addPickingButtons(int left, int top) {
        addRenderableWidget(toggle(left, top, "random", settings.random(), GadgetSettings::withRandom));
        clumping = addRenderableWidget(new OptionButton<>(left, top + BUTTON_SPACING, false,
                Component.translatable("screen.palettegadgets.clumping"), List.of(Clumping.values()), settings.clumping(),
                value -> new OptionButton.Look("clumping_" + value.getSerializedName(), value.displayName(), value.description()),
                value -> change(settings.withClumping(value))));
        pattern = addRenderableWidget(new OptionButton<>(left, top + 2 * BUTTON_SPACING, false,
                Component.translatable("screen.palettegadgets.pattern"), List.of(false, true), settings.locked(),
                locked -> new OptionButton.Look(locked ? "locked" : "unlocked",
                        Component.translatable("screen.palettegadgets.pattern" + (locked ? ".locked" : ".unlocked")),
                        Component.translatable("screen.palettegadgets.pattern.tooltip")),
                locked -> change(settings.withLocked(locked))));
    }

    private void addGradientButtons(int left, int top) {
        GradientSettings gradient = settings.gradient();
        addRenderableWidget(actionButton(left, top, gradient.exchange(),
                exchange -> settings.withGradient(settings.gradient().withExchange(exchange))));
        points = addRenderableWidget(new OptionButton<>(left, top + BUTTON_SPACING, false,
                Component.translatable("screen.palettegadgets.points"), List.of(false, true), gradient.setDirection(), direction -> {
                    String name = !direction ? "area" : settings.gradient().radial() ? "center" : "direction";
                    return new OptionButton.Look("points_" + name, Component.translatable("screen.palettegadgets.points." + name),
                            Component.translatable("screen.palettegadgets.points." + name + ".tooltip"));
                }, direction -> change(settings.withGradient(settings.gradient().withSetDirection(direction)))));
        addRenderableWidget(new OptionButton<>(left, top + 2 * BUTTON_SPACING, false,
                Component.translatable("screen.palettegadgets.shape"), List.of(FadeDirection.values()), gradient.direction(), direction -> {
                    String name = direction.getSerializedName();
                    return new OptionButton.Look(name, Component.translatable("screen.palettegadgets.shape." + name),
                            Component.translatable("screen.palettegadgets.shape." + name + ".tooltip"));
                }, direction -> change(settings.withGradient(settings.gradient().withDirection(direction)))));
        addRenderableWidget(new OptionButton<>(left, top + 3 * BUTTON_SPACING, false,
                Component.translatable("screen.palettegadgets.blend"), List.of(Clumping.values()), settings.clumping(),
                value -> new OptionButton.Look("clumping_" + value.getSerializedName(),
                        value == Clumping.OFF ? Component.translatable("screen.palettegadgets.blend.dithered")
                                : Component.translatable("screen.palettegadgets.blend.clumped", value.displayName()),
                        value == Clumping.OFF ? Component.translatable("screen.palettegadgets.blend.dithered.tooltip") : value.description()),
                value -> change(settings.withClumping(value))));
    }

    private void addArrayButtons(int left, int top) {
        addRenderableWidget(actionButton(left, top, settings.array().exchange(),
                exchange -> settings.withArray(settings.array().withExchange(exchange))));
        points = addRenderableWidget(new OptionButton<>(left, top + BUTTON_SPACING, false,
                Component.translatable("screen.palettegadgets.points"), List.of(false, true), settings.array().setCenter(), center -> {
                    String name = center ? "center" : "area";
                    return new OptionButton.Look("points_" + name, Component.translatable("screen.palettegadgets.points." + name),
                            Component.translatable("screen.palettegadgets.points.array." + name + ".tooltip"));
                }, center -> change(settings.withArray(settings.array().withSetCenter(center)))));
        addRenderableWidget(toggle(left, top + 2 * BUTTON_SPACING, "original", settings.array().originalCounts(),
                (all, counts) -> all.withArray(all.array().withOriginalCounts(counts))));
    }

    private void addArraySliders() {
        int sliderWidth = 96;
        int y = centerY + 75;
        ArraySettings array = settings.array();
        addRenderableWidget(new NumberSlider(centerX - sliderWidth * 3 / 2 - 4, y, sliderWidth, 16,
                ArraySettings.MIN_COPIES, ArraySettings.MAX_COPIES, 1, array.copies(), "screen.palettegadgets.copies",
                copies -> change(settings.withArray(settings.array().withCopies(copies)))));
        startAngle = addRenderableWidget(new NumberSlider(centerX - sliderWidth / 2, y, sliderWidth, 16,
                0, 355, 5, array.startAngle(), "screen.palettegadgets.start_angle",
                angle -> change(settings.withArray(settings.array().withStartAngle(angle)))));
        startAngle.setTooltip(Tooltip.create(Component.translatable("screen.palettegadgets.start_angle.tooltip")));
        wallRadius = addRenderableWidget(new NumberSlider(centerX + sliderWidth / 2 + 4, y, sliderWidth, 16,
                0, ArraySettings.MAX_WALL_RADIUS, 1, array.wallRadius(), "screen.palettegadgets.wall_radius",
                radius -> change(settings.withArray(settings.array().withWallRadius(radius)))));
        wallRadius.setTooltip(Tooltip.create(Component.translatable("screen.palettegadgets.wall_radius.tooltip")));
    }

    /** The blend width between the blocks of both palettes, and below it a row to choose and save palettes. */
    private void addPaletteControls() {
        addRenderableWidget(new NumberSlider(centerX - 60, centerY + 75, 120, 16, 0, 100, 5, settings.gradient().blendWidth(),
                "screen.palettegadgets.blend_width", percent -> change(settings.withGradient(settings.gradient().withBlendWidth(percent)))));

        int x = centerX - 156;
        int y = centerY + 98;
        paletteA = addRenderableWidget(new PaletteButton(x, y, 72, "screen.palettegadgets.palette_a", () -> saved.names(),
                name -> change(settings.withGradient(settings.gradient().withPalettes(name, settings.gradient().paletteB())))));
        paletteB = addRenderableWidget(new PaletteButton(x + 76, y, 72, "screen.palettegadgets.palette_b", () -> saved.names(),
                name -> change(settings.withGradient(settings.gradient().withPalettes(settings.gradient().paletteA(), name)))));
        String typed = paletteName == null ? unusedName() : paletteName.getValue(); // keep it when the window is resized
        paletteName = addRenderableWidget(new EditBox(font, x + 156, y, 92, 16, Component.translatable("screen.palettegadgets.palette.name")));
        paletteName.setMaxLength(SavedPalettes.MAX_NAME_LENGTH);
        paletteName.setValue(typed);
        Button save = addRenderableWidget(Button.builder(Component.translatable("screen.palettegadgets.palette.save"),
                button -> editPalette(true)).bounds(x + 252, y, 40, 16).build());
        save.setTooltip(Tooltip.create(Component.translatable("screen.palettegadgets.palette.save.tooltip")));
        deletePalette = addRenderableWidget(Button.builder(Component.translatable("screen.palettegadgets.palette.delete"),
                button -> editPalette(false)).bounds(x + 296, y, 16, 16).build());
        deletePalette.setTooltip(Tooltip.create(Component.translatable("screen.palettegadgets.palette.delete.tooltip")));
    }

    private void editPalette(boolean save) {
        PacketDistributor.sendToServer(new EditPalettePayload(SavedPalettes.cleanName(paletteName.getValue()), save));
    }

    /** "Palette 1", or the first number that isn't taken. */
    private String unusedName() {
        int number = 1;
        while (saved.names().contains("Palette " + number)) {
            number++;
        }
        return "Palette " + number;
    }

    private void addRingSliders() {
        int sliderWidth = 96;
        int y = centerY + 75;
        RingSettings ring = settings.ring();
        addRenderableWidget(new NumberSlider(centerX - sliderWidth * 3 / 2 - 4, y, sliderWidth, 16,
                RingSettings.MIN_DIAMETER, RingSettings.MAX_DIAMETER, 2, ring.diameter(), "screen.palettegadgets.diameter",
                diameter -> change(settings.withRing(settings.ring().withDiameter(diameter)))));
        thickness = addRenderableWidget(new NumberSlider(centerX - sliderWidth / 2, y, sliderWidth, 16,
                1, RingShape.maxThickness(ring.diameter()), 1, ring.thickness(), "screen.palettegadgets.thickness",
                blocks -> change(settings.withRing(settings.ring().withThickness(blocks)))));
        addRenderableWidget(new NumberSlider(centerX + sliderWidth / 2 + 4, y, sliderWidth, 16,
                1, RingSettings.MAX_HEIGHT, 1, ring.height(), "screen.palettegadgets.height",
                height -> change(settings.withRing(settings.ring().withHeight(height)))));
    }

    private OptionButton<Boolean> actionButton(int x, int y, boolean current, Function<Boolean, GadgetSettings> with) {
        String key = "screen.palettegadgets.exchange";
        return new OptionButton<>(x, y, false, Component.translatable(key), List.of(false, true), current,
                exchange -> new OptionButton.Look(exchange ? "action_exchange" : "action_place",
                        Component.translatable(key + (exchange ? ".swap" : ".place")), Component.translatable(key + (exchange ? ".on" : ".off"))),
                exchange -> change(with.apply(exchange)));
    }

    /** An on/off button. Its name decides the icon and texts. */
    private OptionButton<Boolean> toggle(int x, int y, String name, boolean value, BiFunction<GadgetSettings, Boolean, GadgetSettings> with) {
        String key = "screen.palettegadgets." + name;
        // Connected means something slightly different on some tools.
        String variant = item instanceof AnchoredGadgetItem && name.equals("connected") ? ".ring" : "";
        return new OptionButton<>(x, y, x > centerX, Component.translatable(key), List.of(false, true), value,
                on -> look(name, variant, on), on -> change(with.apply(settings, on)));
    }

    private static OptionButton.Look look(String name, String variant, boolean on) {
        return new OptionButton.Look(name, on ? CommonComponents.OPTION_ON : CommonComponents.OPTION_OFF,
                Component.translatable("screen.palettegadgets." + name + variant + (on ? ".on" : ".off")));
    }

    private void change(GadgetSettings changed) {
        settings = changed;
        PacketDistributor.sendToServer(new GadgetSettingsPayload(changed));
        refresh();
    }

    /** Greys out options that do nothing right now, rather than hiding them, so the others don't move around. */
    private void refresh() {
        if (gradients) {
            GradientSettings gradient = settings.gradient();
            fuzzy.active = connected.active = gradient.exchange();
            points.show(gradient.setDirection()); // its texts depend on the direction
            paletteA.show(gradient.paletteA());
            paletteB.show(gradient.paletteB());
            deletePalette.active = saved.names().contains(SavedPalettes.cleanName(paletteName.getValue()));
            updateExample();
            return;
        }
        if (arrays) {
            ArraySettings array = settings.array();
            fuzzy.active = connected.active = array.exchange();
            startAngle.active = !array.originalCounts(); // the original is where it starts
            wallRadius.setLabel(array.wallRadius() == 0 ? "screen.palettegadgets.wall_radius.off" : "screen.palettegadgets.wall_radius");
            points.show(array.setCenter());
            return;
        }
        if (rings) {
            RingSettings ring = settings.ring();
            thickness.show(ring.thickness(), RingShape.maxThickness(ring.diameter())); // the width limits it
            thickness.setLabel(ring.isSolid() ? "screen.palettegadgets.solid" : "screen.palettegadgets.thickness");
            fuzzy.active = connected.active = ring.exchange();
        }
        clumping.active = pattern.active = settings.random();
        pattern.show(settings.locked());
    }

    private ItemStack tool() {
        return GadgetSettingsPayload.heldTool(minecraft.player);
    }

    @Override
    public void tick() {
        ItemStack tool = tool();
        if (!tool.is(item)) {
            onClose();
            return;
        }
        // Locking can fail on the server, when the hotbar has no blocks, so follow what the tool really says.
        settings = settings.withLocked(GadgetSettings.of(tool).locked());
        SavedPalettes nowSaved = tool.getOrDefault(ModDataComponents.SAVED_PALETTES, SavedPalettes.EMPTY);
        if (gradients && !nowSaved.equals(saved)) {
            boolean added = nowSaved.names().size() > saved.names().size();
            saved = nowSaved;
            // The server may have put a new palette to use.
            GradientSettings actual = GadgetSettings.of(tool).gradient();
            settings = settings.withGradient(settings.gradient().withPalettes(actual.paletteA(), actual.paletteB()));
            if (added) {
                paletteName.setValue(unusedName()); // ready for the next one
            }
        }
        refresh();
    }

    /** Only darkens the world a little, without the usual blur, so the outline of the shape stays visible. */
    @Override
    public void renderBackground(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        graphics.fill(0, 0, width, height, 0x70000000);
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        super.render(graphics, mouseX, mouseY, partialTick);
        ItemStack tool = tool();
        if (!tool.is(item)) {
            return; // closes on the next tick
        }
        graphics.drawCenteredString(font, title, centerX, centerY - 96, 0xFFFFFF);
        drawPower(graphics, tool);
        if (gradients) {
            drawGradient(graphics);
            ShapePreview.drawText(graphics, centerX, centerY + 63);
            return;
        }
        if (arrays) {
            drawArray(graphics, tool);
            ShapePreview.drawText(graphics, centerX, centerY + 63);
            drawApproximateWarning(graphics);
            return;
        }
        LockedPalette blocks = blocksInUse(tool);
        if (rings) {
            drawRing(graphics);
            ShapePreview.drawText(graphics, centerX, centerY + 63);
        } else {
            drawMixWheel(graphics, tool, blocks);
        }
        drawBlocks(graphics, blocks, mouseX, mouseY);
    }

    /** The ring from above, as big as fits. */
    private void drawRing(GuiGraphics graphics) {
        Wheel.drawSlice(graphics, centerX, centerY, 0, 1, 0, Wheel.OUTER, 0xC0202228);
        RingShape ring = settings.ring().shape();
        int cell = Math.min(16, (2 * Wheel.OUTER - 10) / ring.diameter());
        int left = centerX - ring.diameter() * cell / 2;
        int top = centerY - ring.diameter() * cell / 2;
        int gap = cell > 3 ? 1 : 0; // shows the separate blocks, if there is room
        for (int x = 0; x < ring.diameter(); x++) {
            for (int z = 0; z < ring.diameter(); z++) {
                boolean isCenter = x == ring.radius() && z == ring.radius();
                if (isCenter || ring.contains(x - ring.radius(), z - ring.radius())) {
                    graphics.fill(left + x * cell, top + z * cell, left + (x + 1) * cell - gap, top + (z + 1) * cell - gap,
                            isCenter ? 0xFFFFD060 : settings.ring().exchange() ? 0xFFF2AE30 : 0xFF62E07F);
                }
            }
        }
    }

    /** All copies from above, turning like the hand of a clock, with north at the top. The original is white. */
    private void drawArray(GuiGraphics graphics, ItemStack tool) {
        Wheel.drawSlice(graphics, centerX, centerY, 0, 1, 0, Wheel.OUTER, 0xC0202228);
        ArraySettings array = settings.array();
        int color = array.exchange() ? 0xFFF2AE30 : 0xFF62E07F;
        CapturedRegion source = tool.get(ModDataComponents.ARRAY_SOURCE);
        Optional<BlockPos> center = RingGadgetItem.center(minecraft.level, tool);
        ArrayLayout layout = PolarArrayGadgetItem.layout(minecraft.level, tool).orElse(null);
        if (source == null || center.isEmpty() || layout == null) { // nothing to copy yet, so only show the angles
            for (int i = 0; i < array.copies(); i++) {
                double turn = (double) i / array.copies() + array.turn() / 360.0;
                int x = (int) Math.round(centerX + Wheel.x(turn, Wheel.OUTER - 14));
                int y = (int) Math.round(centerY + Wheel.y(turn, Wheel.OUTER - 14));
                graphics.fill(x - 2, y - 2, x + 2, y + 2, i == 0 && array.originalCounts() ? 0xFFFFFFFF : color);
            }
            graphics.fill(centerX - 2, centerY - 2, centerX + 2, centerY + 2, 0xFFFFD060);
            return;
        }
        if (layout != drawnLayout) {
            drawnLayout = layout;
            drawing = new TopView(source.blocks().keySet(), layout.blocks().keySet(), center.get(), Wheel.OUTER - 5);
        }
        drawing.draw(graphics, centerX, centerY, color);
    }

    private void drawApproximateWarning(GuiGraphics graphics) {
        int approximate = settings.array().approximate();
        if (approximate == 0) {
            graphics.drawCenteredString(font, Component.translatable("screen.palettegadgets.array.exact"), centerX, centerY + 97, 0xA0A0A0);
            return;
        }
        int y = centerY + 97;
        for (FormattedCharSequence line : font.split(Component.translatable("screen.palettegadgets.array.approximate",
                approximate, settings.array().built()), 300)) {
            graphics.drawCenteredString(font, line, centerX, y, 0xFFD060);
            y += 10;
        }
    }

    /** What the fade looks like on a small area, in the colors blocks have on maps. */
    private void updateExample() {
        GradientSettings gradient = settings.gradient();
        int last = EXAMPLE_SIZE - 1;
        BlockPos middle = new BlockPos(last / 2, 0, last / 2);
        Gradient example = switch (gradient.direction()) {
            case LINEAR -> new Gradient(false, BlockPos.ZERO, new BlockPos(last, 0, 0), gradient.blendWidth());
            // The example is flat, with z going down the screen.
            case VERTICAL -> new Gradient(false, new BlockPos(0, 0, last), BlockPos.ZERO, gradient.blendWidth());
            case RADIAL -> new Gradient(true, middle, new BlockPos(last, 0, last / 2), gradient.blendWidth());
        };
        List<WeightedEntry<Integer>> first = colors(gradient.paletteA(), 0x62E07F);
        List<WeightedEntry<Integer>> second = colors(gradient.paletteB(), 0xF2AE30);
        for (int x = 0; x < EXAMPLE_SIZE; x++) {
            for (int z = 0; z < EXAMPLE_SIZE; z++) {
                BlockPos pos = new BlockPos(x, 0, z);
                exampleColors[x][z] = 0xFF000000 | BlendedPicker.pick(first, second, example.chanceOfSecond(pos), String::valueOf, pos,
                        settings.clumping()).orElse(0);
            }
        }
    }

    private List<WeightedEntry<Integer>> colors(String palette, int unset) {
        return saved.find(palette).map(blocks -> blocks.entries().stream()
                .map(entry -> new WeightedEntry<>(BuiltInRegistries.BLOCK.get(entry.value()).defaultMapColor().col, entry.weight())).toList())
                .orElse(List.of(new WeightedEntry<>(unset, 1)));
    }

    private void drawGradient(GuiGraphics graphics) {
        int cell = 4;
        int radius = EXAMPLE_SIZE / 2;
        for (int x = 0; x < EXAMPLE_SIZE; x++) {
            for (int z = 0; z < EXAMPLE_SIZE; z++) {
                if ((x - radius) * (x - radius) + (z - radius) * (z - radius) <= (radius + 0.5) * (radius + 0.5)) {
                    int left = centerX - EXAMPLE_SIZE * cell / 2 + x * cell;
                    int top = centerY - EXAMPLE_SIZE * cell / 2 + z * cell;
                    graphics.fill(left, top, left + cell, top + cell, exampleColors[x][z]);
                }
            }
        }
        drawPaletteIcons(graphics, settings.gradient().paletteA(), centerX - 64, -1);
        drawPaletteIcons(graphics, settings.gradient().paletteB(), centerX + 64, 1);
    }

    /** The first few blocks of a palette, going left or right from a point. */
    private void drawPaletteIcons(GuiGraphics graphics, String palette, int x, int direction) {
        List<WeightedEntry<ResourceLocation>> entries = saved.find(palette).map(LockedPalette::entries).orElse(List.of());
        for (int i = 0; i < Math.min(entries.size(), 5); i++) {
            graphics.renderItem(icon(entries.get(i).value()), direction < 0 ? x - 17 * (i + 1) : x + 1 + 17 * i, centerY + 75);
        }
    }

    private void drawPower(GuiGraphics graphics, ItemStack tool) {
        graphics.drawCenteredString(font, PaletteGadgetItem.powerText(tool), centerX, centerY - 84, 0xFF7070);
        int left = centerX - 50;
        int y = centerY - 72;
        graphics.fill(left - 1, y - 1, left + 101, y + 4, 0xFF101114);
        graphics.fill(left, y, left + Math.round(100F * GadgetEnergy.get(tool) / Config.toolCapacity()), y + 3, 0xFFE63333);
    }

    /** What the tool would use right now: the picked block, the locked pattern or the hotbar's mix. */
    private LockedPalette blocksInUse(ItemStack tool) {
        if (!settings.random()) {
            ResourceLocation selected = tool.get(ModDataComponents.SELECTED_BLOCK);
            return new LockedPalette(selected == null ? List.of() : List.of(new WeightedEntry<>(selected, 1)));
        }
        LockedPalette locked = tool.get(ModDataComponents.LOCKED_PALETTE);
        return locked != null ? locked : LockedPalette.capture(minecraft.player.getInventory());
    }

    private static ItemStack icon(ResourceLocation block) {
        return new ItemStack(BuiltInRegistries.ITEM.get(block)); // air, so nothing, if its mod was removed
    }

    /** Each block's slice is as big as its share. */
    private void drawMixWheel(GuiGraphics graphics, ItemStack tool, LockedPalette blocks) {
        int total = blocks.entries().stream().mapToInt(WeightedEntry::weight).sum();
        if (total == 0) {
            Wheel.drawSlice(graphics, centerX, centerY, 0, 1, Wheel.INNER + 2, Wheel.OUTER, 0xC0202228);
        }
        double from = 0;
        int index = 0;
        for (WeightedEntry<ResourceLocation> entry : blocks.entries()) {
            double share = (double) entry.weight() / total;
            double gap = blocks.entries().size() > 1 ? Math.min(0.003, share / 4) : 0;
            Wheel.drawSlice(graphics, centerX, centerY, from + gap, from + share - gap, Wheel.INNER + 2, Wheel.OUTER,
                    index++ % 2 == 0 ? 0xD0383C48 : 0xD0585C68);
            if (share > 0.07) { // otherwise the icon wouldn't fit
                double middle = blocks.entries().size() > 1 ? from + share / 2 : 0;
                graphics.renderItem(icon(entry.value()), (int) Math.round(centerX + Wheel.x(middle, Wheel.MIDDLE)) - 8,
                        (int) Math.round(centerY + Wheel.y(middle, Wheel.MIDDLE)) - 8);
            }
            from += share;
        }
        Wheel.drawSlice(graphics, centerX, centerY, 0, 1, 0, Wheel.INNER, 0xE0202228);
        graphics.pose().pushPose();
        graphics.pose().translate(centerX - 16, centerY - 16, 0);
        graphics.pose().scale(2, 2, 1);
        graphics.renderItem(tool, 0, 0);
        graphics.pose().popPose();
    }

    /** A row of the blocks in use, with their shares. */
    private void drawBlocks(GuiGraphics graphics, LockedPalette blocks, int mouseX, int mouseY) {
        int y = centerY + 96;
        List<WeightedEntry<ResourceLocation>> entries = blocks.entries();
        if (entries.isEmpty()) {
            graphics.drawCenteredString(font, settings.random()
                    ? Component.translatable("message.palettegadgets.no_blocks") : item.pickHint(), centerX, y + 4, 0xFFD060);
            return;
        }
        if (!settings.random()) {
            graphics.renderItem(icon(entries.getFirst().value()), centerX - 8, y);
            graphics.drawCenteredString(font, LockedPalette.nameOf(entries.getFirst().value()), centerX, y + 17, 0xFFD060);
            return;
        }
        int total = entries.stream().mapToInt(WeightedEntry::weight).sum();
        int shown = Math.min(entries.size(), MAX_SHOWN_BLOCKS);
        int spacing = 28;
        for (int i = 0; i < shown; i++) {
            WeightedEntry<ResourceLocation> entry = entries.get(i);
            int middle = centerX + (2 * i - shown + 1) * spacing / 2;
            graphics.renderItem(icon(entry.value()), middle - 8, y);
            graphics.drawCenteredString(font, Math.round(100.0 * entry.weight() / total) + "%", middle, y + 17, 0xFFD060);
            if (Math.abs(mouseX - middle) <= 8 && mouseY >= y && mouseY < y + 16) {
                graphics.renderTooltip(font, LockedPalette.nameOf(entry.value()), mouseX, mouseY);
            }
        }
    }

    /** Pressing the settings key again closes the menu. */
    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        // If the player changed the key to a single letter, it must still be possible to type that letter in a name.
        boolean typing = gradients && paletteName.isFocused() && PaletteGadgetsClient.OPEN_SETTINGS.getKeyModifier() == KeyModifier.NONE;
        if (!typing && PaletteGadgetsClient.OPEN_SETTINGS.isActiveAndMatches(InputConstants.getKey(keyCode, scanCode))) {
            onClose();
            return true;
        }
        if (gradients && paletteName.isFocused() && keyCode == GLFW.GLFW_KEY_ENTER) {
            editPalette(true);
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    /** Keeps the game running in singleplayer, so changes reach the server while the menu is open. */
    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
