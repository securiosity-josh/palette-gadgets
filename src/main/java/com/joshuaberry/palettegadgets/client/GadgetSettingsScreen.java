package com.joshuaberry.palettegadgets.client;

import java.util.List;
import java.util.function.BiFunction;
import java.util.function.Function;

import com.joshuaberry.palettegadgets.Config;
import com.joshuaberry.palettegadgets.area.FadeDirection;
import com.joshuaberry.palettegadgets.area.Gradient;
import com.joshuaberry.palettegadgets.area.RingShape;
import com.joshuaberry.palettegadgets.energy.GadgetEnergy;
import com.joshuaberry.palettegadgets.item.GadgetSettings;
import com.joshuaberry.palettegadgets.item.GradientGadgetItem;
import com.joshuaberry.palettegadgets.item.GradientSettings;
import com.joshuaberry.palettegadgets.item.PaletteGadgetItem;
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
import com.joshuaberry.palettegadgets.placement.NetworkLinks;
import com.joshuaberry.palettegadgets.placement.StoredBlocks;
import com.joshuaberry.palettegadgets.registry.ModDataComponents;
import com.mojang.blaze3d.platform.InputConstants;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.client.settings.KeyModifier;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;

/**
 * The menu for changing a held tool's settings. Each change is sent to the server straight away.
 *
 * <p>The layout is inspired by Building Gadgets: a wheel in the middle with icon buttons on both sides. On the
 * Texturiser Gadget the wheel shows the mix of blocks, on the Ring Gadget the ring from above, and on the Gradient Gadget an example
 * of the fade.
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
    private GadgetSettings settings;
    private int centerX;
    private int centerY;

    private NumberSlider thickness; // only on the Ring Gadget
    private OptionButton<Clumping> clumping; // these two are not on the Gradient Gadget
    private OptionButton<Boolean> pattern;
    private OptionButton<Boolean> fuzzy;
    private OptionButton<Boolean> connected;

    // Only on the Gradient Gadget.
    private OptionButton<Boolean> points;
    private PaletteButton paletteA;
    private PaletteButton paletteB;
    private EditBox paletteName;
    private Button deletePalette;
    private SavedPalettes saved;
    private final int[][] exampleColors = new int[EXAMPLE_SIZE][EXAMPLE_SIZE];

    public GadgetSettingsScreen(ItemStack tool) {
        super(tool.getHoverName());
        this.settings = GadgetSettings.of(tool);
        this.item = (PaletteGadgetItem) tool.getItem();
        this.rings = item instanceof RingGadgetItem;
        this.gradients = item instanceof GradientGadgetItem;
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
        } else {
            addRenderableWidget(new NumberSlider(centerX - SLIDER_WIDTH / 2, centerY + 75, SLIDER_WIDTH, 16,
                    1, GadgetSettings.MAX_AREA, 1, settings.area(), "screen.palettegadgets.area", size -> change(settings.withArea(size))));
        }

        // Left: which blocks to use.
        int left = centerX - COLUMN_DISTANCE - IconButton.SIZE;
        int top = centerY - BUTTON_SPACING - IconButton.SIZE / 2;
        if (gradients) {
            addGradientButtons(left, top - BUTTON_SPACING / 2);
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
                    ClientPacketDistributor.sendToServer(new UndoPayload());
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
        ClientPacketDistributor.sendToServer(new EditPalettePayload(SavedPalettes.cleanName(paletteName.getValue()), save));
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
        String variant = (rings || gradients) && name.equals("connected") ? ".ring" : "";
        return new OptionButton<>(x, y, x > centerX, Component.translatable(key), List.of(false, true), value,
                on -> look(name, variant, on), on -> change(with.apply(settings, on)));
    }

    private static OptionButton.Look look(String name, String variant, boolean on) {
        return new OptionButton.Look(name, on ? CommonComponents.OPTION_ON : CommonComponents.OPTION_OFF,
                Component.translatable("screen.palettegadgets." + name + variant + (on ? ".on" : ".off")));
    }

    private void change(GadgetSettings changed) {
        settings = changed;
        ClientPacketDistributor.sendToServer(new GadgetSettingsPayload(changed));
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
    public void extractBackground(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        graphics.fill(0, 0, width, height, 0x70000000);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        super.extractRenderState(graphics, mouseX, mouseY, partialTick);
        ItemStack tool = tool();
        if (!tool.is(item)) {
            return; // closes on the next tick
        }
        graphics.centeredText(font, title, centerX, centerY - 96, 0xFFFFFFFF);
        drawPower(graphics, tool);
        NetworkLinks.Status network = StoredBlocks.network(minecraft.player);
        if (network != NetworkLinks.Status.UNLINKED) {
            graphics.text(font, network.text(), 6, 6, network == NetworkLinks.Status.CONNECTED ? 0xFF62E07F : 0xFFFF7070);
        }
        if (gradients) {
            drawGradient(graphics);
            ShapePreview.drawText(graphics, centerX, centerY + 63);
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
    private void drawRing(GuiGraphicsExtractor graphics) {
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
                .map(entry -> new WeightedEntry<>(BuiltInRegistries.BLOCK.getValue(entry.value()).defaultMapColor().col, entry.weight())).toList())
                .orElse(List.of(new WeightedEntry<>(unset, 1)));
    }

    private void drawGradient(GuiGraphicsExtractor graphics) {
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
    private void drawPaletteIcons(GuiGraphicsExtractor graphics, String palette, int x, int direction) {
        List<WeightedEntry<Identifier>> entries = saved.find(palette).map(LockedPalette::entries).orElse(List.of());
        for (int i = 0; i < Math.min(entries.size(), 5); i++) {
            graphics.item(icon(entries.get(i).value()), direction < 0 ? x - 17 * (i + 1) : x + 1 + 17 * i, centerY + 75);
        }
    }

    private void drawPower(GuiGraphicsExtractor graphics, ItemStack tool) {
        graphics.centeredText(font, PaletteGadgetItem.powerText(tool), centerX, centerY - 84, 0xFFFF7070);
        int left = centerX - 50;
        int y = centerY - 72;
        graphics.fill(left - 1, y - 1, left + 101, y + 4, 0xFF101114);
        graphics.fill(left, y, left + Math.round(100F * GadgetEnergy.get(tool) / Config.toolCapacity()), y + 3, 0xFFE63333);
    }

    /** What the tool would use right now: the picked block, the locked pattern or the hotbar's mix. */
    private LockedPalette blocksInUse(ItemStack tool) {
        if (!settings.random()) {
            Identifier selected = tool.get(ModDataComponents.SELECTED_BLOCK);
            return new LockedPalette(selected == null ? List.of() : List.of(new WeightedEntry<>(selected, 1)));
        }
        LockedPalette locked = tool.get(ModDataComponents.LOCKED_PALETTE);
        return locked != null ? locked : LockedPalette.capture(minecraft.player.getInventory());
    }

    private static ItemStack icon(Identifier block) {
        return new ItemStack(BuiltInRegistries.ITEM.getValue(block)); // air, so nothing, if its mod was removed
    }

    /** Each block's slice is as big as its share. */
    private void drawMixWheel(GuiGraphicsExtractor graphics, ItemStack tool, LockedPalette blocks) {
        int total = blocks.entries().stream().mapToInt(WeightedEntry::weight).sum();
        if (total == 0) {
            Wheel.drawSlice(graphics, centerX, centerY, 0, 1, Wheel.INNER + 2, Wheel.OUTER, 0xC0202228);
        }
        double from = 0;
        int index = 0;
        for (WeightedEntry<Identifier> entry : blocks.entries()) {
            double share = (double) entry.weight() / total;
            double gap = blocks.entries().size() > 1 ? Math.min(0.003, share / 4) : 0;
            Wheel.drawSlice(graphics, centerX, centerY, from + gap, from + share - gap, Wheel.INNER + 2, Wheel.OUTER,
                    index++ % 2 == 0 ? 0xD0383C48 : 0xD0585C68);
            if (share > 0.07) { // otherwise the icon wouldn't fit
                double middle = blocks.entries().size() > 1 ? from + share / 2 : 0;
                graphics.item(icon(entry.value()), (int) Math.round(centerX + Wheel.x(middle, Wheel.MIDDLE)) - 8,
                        (int) Math.round(centerY + Wheel.y(middle, Wheel.MIDDLE)) - 8);
            }
            from += share;
        }
        Wheel.drawSlice(graphics, centerX, centerY, 0, 1, 0, Wheel.INNER, 0xE0202228);
        graphics.pose().pushMatrix();
        graphics.pose().translate(centerX - 16, centerY - 16);
        graphics.pose().scale(2, 2);
        graphics.item(tool, 0, 0);
        graphics.pose().popMatrix();
    }

    /** A row of the blocks in use, with their shares. */
    private void drawBlocks(GuiGraphicsExtractor graphics, LockedPalette blocks, int mouseX, int mouseY) {
        int y = centerY + 96;
        List<WeightedEntry<Identifier>> entries = blocks.entries();
        if (entries.isEmpty()) {
            graphics.centeredText(font, settings.random()
                    ? Component.translatable("message.palettegadgets.no_blocks") : item.pickHint(), centerX, y + 4, 0xFFFFD060);
            return;
        }
        if (!settings.random()) {
            graphics.item(icon(entries.getFirst().value()), centerX - 8, y);
            graphics.centeredText(font, LockedPalette.nameOf(entries.getFirst().value()), centerX, y + 17, 0xFFFFD060);
            return;
        }
        int total = entries.stream().mapToInt(WeightedEntry::weight).sum();
        int shown = Math.min(entries.size(), MAX_SHOWN_BLOCKS);
        int spacing = 28;
        for (int i = 0; i < shown; i++) {
            WeightedEntry<Identifier> entry = entries.get(i);
            int middle = centerX + (2 * i - shown + 1) * spacing / 2;
            graphics.item(icon(entry.value()), middle - 8, y);
            graphics.centeredText(font, Math.round(100.0 * entry.weight() / total) + "%", middle, y + 17, 0xFFFFD060);
            if (Math.abs(mouseX - middle) <= 8 && mouseY >= y && mouseY < y + 16) {
                graphics.setTooltipForNextFrame(font, LockedPalette.nameOf(entry.value()), mouseX, mouseY);
            }
        }
    }

    /** Pressing the settings key again closes the menu. */
    @Override
    public boolean keyPressed(KeyEvent event) {
        // If the player changed the key to a single letter, it must still be possible to type that letter in a name.
        boolean typing = gradients && paletteName.isFocused() && PaletteGadgetsClient.OPEN_SETTINGS.getKeyModifier() == KeyModifier.NONE;
        if (!typing && PaletteGadgetsClient.OPEN_SETTINGS.isActiveAndMatches(InputConstants.getKey(event))) {
            onClose();
            return true;
        }
        if (gradients && paletteName.isFocused() && event.isConfirmation()) {
            editPalette(true);
            return true;
        }
        return super.keyPressed(event);
    }

    /** Keeps the game running in singleplayer, so changes reach the server while the menu is open. */
    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
