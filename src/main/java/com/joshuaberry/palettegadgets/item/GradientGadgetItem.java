package com.joshuaberry.palettegadgets.item;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import com.joshuaberry.palettegadgets.area.FadeDirection;
import com.joshuaberry.palettegadgets.area.Gradient;
import com.joshuaberry.palettegadgets.palette.BlendedPicker;
import com.joshuaberry.palettegadgets.palette.Clumping;
import com.joshuaberry.palettegadgets.palette.LockedPalette;
import com.joshuaberry.palettegadgets.palette.SavedPalettes;
import com.joshuaberry.palettegadgets.registry.ModDataComponents;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.phys.BlockHitResult;

/** Fills a box with one saved palette fading into another, or swaps the blocks that are already there. */
public class GradientGadgetItem extends AnchoredGadgetItem {
    /** The biggest box, counting everything inside it. Looking through more than this could make the game stutter. */
    private static final int MAX_VOLUME = 64_000;

    public GradientGadgetItem(Properties properties) {
        // The corners already say exactly what to change. Without this, a finished fade could only be redone one type at a time.
        super(properties.component(ModDataComponents.FUZZY.get(), true));
    }

    @Override
    public GadgetAction action(ItemStack tool) {
        return GadgetSettings.of(tool).gradient().exchange() ? GadgetAction.EXCHANGE : GadgetAction.BUILD;
    }

    /** The points set in this dimension. */
    public static Optional<GradientPoints> points(Level level, ItemStack tool) {
        return Optional.ofNullable(tool.get(ModDataComponents.GRADIENT_POINTS)).filter(points -> points.dimension() == level.dimension());
    }

    /** Everything needed to choose blocks, looked up once instead of for every position. */
    private record Fill(Gradient gradient, LockedPalette first, LockedPalette second, Clumping clumping) {
        Optional<ResourceLocation> at(BlockPos pos) {
            return BlendedPicker.pick(first.entries(), second.entries(), gradient.chanceOfSecond(pos), ResourceLocation::toString, pos, clumping);
        }
    }

    private static Optional<Fill> fill(Level level, ItemStack tool) {
        GadgetSettings settings = GadgetSettings.of(tool);
        SavedPalettes saved = tool.getOrDefault(ModDataComponents.SAVED_PALETTES, SavedPalettes.EMPTY);
        return points(level, tool).flatMap(points -> points.gradient(settings.gradient()))
                .flatMap(gradient -> saved.find(settings.gradient().paletteA())
                        .flatMap(first -> saved.find(settings.gradient().paletteB())
                                .map(second -> new Fill(gradient, first, second, settings.clumping()))));
    }

    @Override
    protected boolean onSneakClick(ServerLevel level, Player player, ItemStack tool, BlockHitResult hit) {
        BlockPos pos = hit.getBlockPos().immutable();
        GradientSettings settings = GadgetSettings.of(tool).gradient();
        GradientPoints points = points(level, tool).orElse(GradientPoints.none(level.dimension()));
        GradientPoints changed;
        String message;
        if (!settings.setDirection()) {
            changed = points.withNextCorner(pos);
            message = changed.corner2().isPresent() ? "corner2_set" : "corner1_set";
        } else if (settings.radial()) {
            changed = points.withCenter(pos);
            message = "center_set";
        } else {
            changed = points.withNextEnd(pos);
            message = changed.end().isPresent() ? "end_set" : "start_set";
        }
        tool.set(ModDataComponents.GRADIENT_POINTS, changed);
        player.displayClientMessage(Component.translatable("message.palettegadgets.gradient." + message, pos.toShortString()), true);
        return true;
    }

    @Override
    protected Optional<Component> findMissing(Level level, ItemStack tool) {
        Optional<GradientPoints> points = points(level, tool);
        if (points.isEmpty() && tool.has(ModDataComponents.GRADIENT_POINTS)) {
            return Optional.of(Component.translatable("message.palettegadgets.gradient.other_dimension"));
        }
        if (points.flatMap(GradientPoints::corner1).isEmpty()) {
            return Optional.of(Component.translatable("message.palettegadgets.gradient.needs_corner1"));
        }
        Optional<BoundingBox> box = points.flatMap(GradientPoints::area);
        if (box.isEmpty()) {
            return Optional.of(Component.translatable("message.palettegadgets.gradient.needs_corner2"));
        }
        long volume = (long) box.get().getXSpan() * box.get().getYSpan() * box.get().getZSpan();
        if (volume > MAX_VOLUME) {
            return Optional.of(Component.translatable("message.palettegadgets.gradient.area_too_big",
                    String.format("%,d", volume), String.format("%,d", MAX_VOLUME)));
        }
        Optional<Fill> fill = fill(level, tool);
        if (fill.isEmpty()) {
            return Optional.of(Component.translatable("message.palettegadgets.gradient.needs_palettes", Component.keybind(SETTINGS_KEY_NAME)));
        }
        return fill.get().gradient().start().equals(fill.get().gradient().end())
                ? Optional.of(Component.translatable(GadgetSettings.of(tool).gradient().direction() == FadeDirection.VERTICAL
                        ? "message.palettegadgets.gradient.no_height" : "message.palettegadgets.gradient.no_length"))
                : Optional.empty();
    }

    /** The start and end can be right here while the area is still where the last build was, so say that it is about the area. */
    @Override
    protected Component tooFar(int distance) {
        return Component.translatable("message.palettegadgets.gradient.too_far", distance, Component.keybind(SETTINGS_KEY_NAME));
    }

    @Override
    public Optional<BoundingBox> bounds(Level level, ItemStack tool) {
        return points(level, tool).flatMap(GradientPoints::area);
    }

    @Override
    protected List<BlockPos> positions(Level level, ItemStack tool) {
        BoundingBox box = bounds(level, tool).orElseThrow();
        List<BlockPos> positions = new ArrayList<>();
        // betweenClosed reuses one position object, so make copies.
        for (BlockPos pos : BlockPos.betweenClosed(box.minX(), box.minY(), box.minZ(), box.maxX(), box.maxY(), box.maxZ())) {
            positions.add(pos.immutable());
        }
        return positions;
    }

    /** Leaves out blocks that are already right, and goes from the start to the end. */
    @Override
    protected List<BlockPos> refineTargets(Level level, ItemStack tool, List<BlockPos> targets) {
        Optional<Fill> fill = fill(level, tool);
        if (fill.isEmpty()) {
            return List.of();
        }
        List<BlockPos> wrong = targets.stream()
                .filter(pos -> !fill.get().at(pos).equals(
                        Optional.of(BuiltInRegistries.ITEM.getKey(level.getBlockState(pos).getBlock().asItem()))))
                .toList();
        if (wrong.size() > maxBlocks()) {
            return wrong; // too many to build, so the order doesn't matter
        }
        record Step(BlockPos pos, double progress) {}
        return wrong.stream()
                .map(pos -> new Step(pos, fill.get().gradient().progress(pos)))
                .sorted(Comparator.comparingDouble(Step::progress))
                .map(Step::pos)
                .toList();
    }

    @Override
    public Set<ResourceLocation> blocksFromAnywhere(ItemStack tool) {
        GradientSettings settings = GadgetSettings.of(tool).gradient();
        SavedPalettes saved = tool.getOrDefault(ModDataComponents.SAVED_PALETTES, SavedPalettes.EMPTY);
        Set<ResourceLocation> blocks = new HashSet<>();
        saved.find(settings.paletteA()).ifPresent(palette -> blocks.addAll(palette.blocks()));
        saved.find(settings.paletteB()).ifPresent(palette -> blocks.addAll(palette.blocks()));
        return blocks;
    }

    /** Always chosen beforehand, in creative mode too, because the blocks don't come from the hotbar's mix. */
    @Override
    BlockPlan plan(Player player, InteractionHand hand, ItemStack tool, BlockHitResult hit, List<BlockPos> targets) {
        Map<BlockPos, ResourceLocation> blocks = new HashMap<>();
        fill(player.level(), tool).ifPresent(fill -> targets.forEach(pos -> fill.at(pos).ifPresent(block -> blocks.put(pos, block))));
        return new BlockPlan(blocks, true);
    }

    /** Uses the first two palettes that are saved, so there is nothing to choose until there is a third. */
    @Override
    protected void onPaletteSaved(ItemStack tool, SavedPalettes saved, String name) {
        GadgetSettings settings = GadgetSettings.of(tool);
        String a = settings.gradient().paletteA();
        String b = settings.gradient().paletteB();
        if (saved.find(a).isEmpty()) {
            a = name;
        } else if (saved.find(b).isEmpty() && !a.equals(name)) {
            b = name;
        }
        tool.set(ModDataComponents.GRADIENT, settings.gradient().withPalettes(a, b));
    }

    @Override
    protected void onNoTargets(Player player, ItemStack tool) {
        player.displayClientMessage(Component.translatable(action(tool) == GadgetAction.EXCHANGE
                ? nothingToSwap(tool)
                : "message.palettegadgets.gradient.nothing_to_build"), true);
    }

    @Override
    public Component pickHint() {
        return Component.translatable("tooltip.palettegadgets.gradient.set_points");
    }

    @Override
    protected void addDetails(ItemStack tool, List<Component> lines) {
        GradientSettings settings = GadgetSettings.of(tool).gradient();
        Optional.ofNullable(tool.get(ModDataComponents.GRADIENT_POINTS)).flatMap(GradientPoints::area).ifPresent(box -> lines.add(
                Component.translatable("tooltip.palettegadgets.gradient.area", box.getXSpan(), box.getYSpan(), box.getZSpan()).withStyle(ChatFormatting.GOLD)));
        for (String slot : List.of("a", "b")) {
            String name = slot.equals("a") ? settings.paletteA() : settings.paletteB();
            if (!name.isEmpty()) {
                lines.add(Component.translatable("screen.palettegadgets.palette_" + slot, name).withStyle(ChatFormatting.GOLD));
            }
        }
        lines.add(Component.translatable("tooltip.palettegadgets.gradient." + settings.direction().getSerializedName(),
                settings.blendWidth()).withStyle(ChatFormatting.GRAY));
        lines.add(Component.translatable(settings.exchange() ? "tooltip.palettegadgets.exchange" : "tooltip.palettegadgets.place")
                .withStyle(ChatFormatting.GRAY));
    }
}
