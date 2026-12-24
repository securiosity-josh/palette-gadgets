package com.joshuaberry.palettegadgets.item;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Deque;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.stream.Collectors;

import com.joshuaberry.palettegadgets.placement.CopiedBlocks;
import com.joshuaberry.palettegadgets.placement.PlannedLevel;
import com.joshuaberry.palettegadgets.registry.ModDataComponents;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentUtils;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;

/**
 * Copies a region and repeats it around a center. Uses the same center as the {@link RingGadgetItem} and the same corners as the
 * {@link GradientGadgetItem}. Unlike the other tools it doesn't mix blocks: every copy is made of the blocks of the original.
 */
public class PolarArrayGadgetItem extends AnchoredGadgetItem {
    /** The furthest a copied block may be from the center. */
    public static final int MAX_RADIUS = 64;
    /** The most positions all copies may have together, before looking at which of them can be built. */
    private static final int MAX_TOTAL = 64_000;

    public PolarArrayGadgetItem(Properties properties) {
        // As on the Gradient Gadget: the shape already says exactly what to change.
        super(properties.component(ModDataComponents.FUZZY.get(), true));
    }

    @Override
    public GadgetAction action(ItemStack tool) {
        return GadgetSettings.of(tool).array().exchange() ? GadgetAction.EXCHANGE : GadgetAction.BUILD;
    }

    @Override
    public boolean mixesBlocks() {
        return false;
    }

    /** The region to copy, if both corners are set in this dimension. */
    public static Optional<BoundingBox> region(Level level, ItemStack tool) {
        return GradientGadgetItem.points(level, tool).flatMap(GradientPoints::area);
    }

    /** Where the copies go, or empty if something isn't set yet. */
    public static Optional<ArrayLayout> layout(Level level, ItemStack tool) {
        CapturedRegion source = tool.get(ModDataComponents.ARRAY_SOURCE);
        ArraySettings settings = GadgetSettings.of(tool).array();
        return source == null || isTooBig(source, settings) ? Optional.empty()
                : RingGadgetItem.center(level, tool).map(center -> ArrayLayout.of(source, center, settings));
    }

    private static boolean isTooBig(CapturedRegion source, ArraySettings settings) {
        return source.blocks().size() * settings.built() > MAX_TOTAL;
    }

    @Override
    protected boolean onSneakClick(ServerLevel level, Player player, ItemStack tool, BlockHitResult hit) {
        BlockPos pos = hit.getBlockPos().immutable();
        GadgetSettings settings = GadgetSettings.of(tool);
        if (settings.array().setCenter()) {
            tool.set(ModDataComponents.RING_CENTER, GlobalPos.of(level.dimension(), pos));
            tell(player, region(level, tool).isPresent() ? capture(level, player, tool)
                    : Component.translatable("message.palettegadgets.ring.center_set", pos.toShortString()));
            return true;
        }
        GradientPoints points = GradientGadgetItem.points(level, tool).orElse(GradientPoints.none(level.dimension())).withNextCorner(pos);
        long volume = points.area().map(box -> (long) box.getXSpan() * box.getYSpan() * box.getZSpan()).orElse(0L);
        if (volume > CapturedRegion.MAX_VOLUME) {
            tell(player, Component.translatable("message.palettegadgets.gradient.area_too_big",
                    String.format("%,d", volume), String.format("%,d", CapturedRegion.MAX_VOLUME)));
            return false; // still waiting for a second corner
        }
        tool.set(ModDataComponents.GRADIENT_POINTS, points);
        tool.remove(ModDataComponents.ARRAY_SOURCE);
        if (points.corner2().isEmpty()) {
            tell(player, Component.translatable("message.palettegadgets.gradient.corner1_set", pos.toShortString()));
        } else if (RingGadgetItem.center(level, tool).isPresent()) {
            tell(player, capture(level, player, tool));
        } else {
            // The next click has to be the center, so no trip to the menu is needed.
            tool.set(ModDataComponents.ARRAY, settings.array().withSetCenter(true));
            tell(player, Component.translatable("message.palettegadgets.array.region_set"));
        }
        return true;
    }

    private static void tell(Player player, Component message) {
        player.displayClientMessage(message, true);
    }

    /** Copies the region as it is now, relative to the center. Returns a message about how it went. */
    private static Component capture(ServerLevel level, Player player, ItemStack tool) {
        tool.remove(ModDataComponents.ARRAY_SOURCE);
        BoundingBox box = region(level, tool).orElseThrow();
        BlockPos center = RingGadgetItem.center(level, tool).orElseThrow();
        if (!level.hasChunksAt(box.minX(), box.minZ(), box.maxX(), box.maxZ())) {
            return Component.translatable("message.palettegadgets.array.not_loaded");
        }
        Map<BlockPos, BlockState> blocks = new HashMap<>();
        Map<String, Component> leftOut = new TreeMap<>(); // sorted by id, each kind once
        int furthest = 0;
        for (BlockPos pos : BlockPos.betweenClosed(box.minX(), box.minY(), box.minZ(), box.maxX(), box.maxY(), box.maxZ())) {
            BlockState state = level.getBlockState(pos);
            if (state.isAir()) {
                continue;
            }
            Optional<BlockState> clean = CopiedBlocks.clean(state);
            if (clean.isEmpty()) {
                leftOut.put(state.getBlock().getDescriptionId(), state.getBlock().getName());
                continue;
            }
            BlockPos relative = pos.subtract(center);
            blocks.put(relative, clean.get());
            furthest = Math.max(furthest, relative.getX() * relative.getX() + relative.getZ() * relative.getZ());
        }
        if (blocks.size() > CapturedRegion.MAX_BLOCKS) {
            return Component.translatable("message.palettegadgets.array.too_many",
                    String.format("%,d", blocks.size()), String.format("%,d", CapturedRegion.MAX_BLOCKS));
        }
        if (furthest > MAX_RADIUS * MAX_RADIUS) {
            return Component.translatable("message.palettegadgets.array.center_too_far", MAX_RADIUS);
        }
        CapturedRegion source = CapturedRegion.of(new BlockPos(box.minX(), box.minY(), box.minZ()).subtract(center),
                new BlockPos(box.getXSpan(), box.getYSpan(), box.getZSpan()), blocks);
        if (!leftOut.isEmpty()) {
            // In the chat, because it can be long and the player should be able to read it again.
            player.displayClientMessage(Component.translatable("message.palettegadgets.array.left_out",
                    ComponentUtils.formatList(List.copyOf(leftOut.values()), Component.literal(", "))).withStyle(ChatFormatting.YELLOW), false);
        }
        if (source.blocks().isEmpty()) {
            return Component.translatable("message.palettegadgets.array.empty");
        }
        tool.set(ModDataComponents.ARRAY_SOURCE, source);
        return Component.translatable("message.palettegadgets.array.captured", String.format("%,d", source.blocks().size()));
    }

    @Override
    protected Optional<Component> findMissing(Level level, ItemStack tool) {
        Optional<GradientPoints> points = GradientGadgetItem.points(level, tool);
        CapturedRegion source = tool.get(ModDataComponents.ARRAY_SOURCE);
        if (source == null) {
            if (points.flatMap(GradientPoints::corner1).isEmpty()) {
                return Optional.of(Component.translatable("message.palettegadgets.gradient.needs_corner1"));
            }
            if (points.flatMap(GradientPoints::corner2).isEmpty()) {
                return Optional.of(Component.translatable("message.palettegadgets.gradient.needs_corner2"));
            }
        }
        if (RingGadgetItem.center(level, tool).isEmpty()) {
            return Optional.of(Component.translatable(tool.has(ModDataComponents.RING_CENTER)
                    ? "message.palettegadgets.ring.other_dimension" : "tooltip.palettegadgets.ring.set_center"));
        }
        if (source == null) {
            return Optional.of(Component.translatable("message.palettegadgets.array.not_captured"));
        }
        ArraySettings settings = GadgetSettings.of(tool).array();
        return isTooBig(source, settings)
                ? Optional.of(Component.translatable("message.palettegadgets.array.too_many_copies", settings.built(),
                        String.format("%,d", source.blocks().size()), String.format("%,d", MAX_TOTAL)))
                : Optional.empty();
    }

    @Override
    protected Component tooFar(int distance) {
        return Component.translatable("message.palettegadgets.array.too_far", distance);
    }

    @Override
    public Optional<BoundingBox> bounds(Level level, ItemStack tool) {
        return layout(level, tool).flatMap(ArrayLayout::bounds);
    }

    @Override
    protected List<BlockPos> positions(Level level, ItemStack tool) {
        return layout(level, tool).map(layout -> List.copyOf(layout.blocks().keySet())).orElse(List.of());
    }

    @Override
    protected List<BlockPos> refineTargets(Level level, ItemStack tool, List<BlockPos> targets) {
        Map<BlockPos, BlockState> blocks = layout(level, tool).map(ArrayLayout::blocks).orElse(Map.of());
        List<BlockPos> wrong = targets.stream().filter(pos -> !CopiedBlocks.looksSame(blocks.get(pos), level.getBlockState(pos))).toList();
        // If it is too many to build, there is no point in working out the details.
        return wrong.size() > maxBlocks() ? wrong : List.copyOf(predict(level, tool, wrong).keySet());
    }

    /**
     * What would really stand at these positions afterwards, in the order to build it. Leaves out what couldn't stay there, such as
     * a torch without a wall, and lets fences and stairs connect to what is around them.
     */
    private Map<BlockPos, BlockState> predict(Level level, ItemStack tool, List<BlockPos> targets) {
        Map<BlockPos, BlockState> blocks = layout(level, tool).map(ArrayLayout::blocks).orElse(Map.of());
        boolean exchange = action(tool) == GadgetAction.EXCHANGE;
        PlannedLevel planned = new PlannedLevel(level);
        List<BlockPos> order = new ArrayList<>();

        // Solid blocks first, because others may lean on them. Then keep trying the ones that miss their support until none is
        // added any more, so chains such as hanging vines work whichever end comes first.
        Deque<BlockPos> waiting = targets.stream().filter(blocks::containsKey)
                .sorted(Comparator.comparing((BlockPos pos) -> !CopiedBlocks.isSolid(blocks.get(pos))))
                .collect(Collectors.toCollection(ArrayDeque::new));
        int before;
        do {
            before = waiting.size();
            for (int i = 0; i < before; i++) {
                BlockPos pos = waiting.remove();
                BlockState state = CopiedBlocks.withWaterAt(blocks.get(pos), level, pos);
                if (exchange ? !CopiedBlocks.isSolid(state) : CopiedBlocks.isTwoHigh(state) && !isFree(planned, pos.above())) {
                    continue;
                }
                if (!state.canSurvive(planned, pos)) {
                    waiting.add(pos);
                } else if (level.isUnobstructed(state, pos, CollisionContext.empty())) { // false if someone stands there
                    put(planned, pos, state);
                    order.add(pos);
                }
            }
        } while (waiting.size() < before);

        // Connecting can change what the neighbours connect to, so go on until nothing changes. A few rounds are always enough
        // for blocks that behave.
        boolean changed = true;
        for (int round = 0; round < 4 && changed; round++) {
            changed = false;
            for (var iterator = order.iterator(); iterator.hasNext();) {
                BlockPos pos = iterator.next();
                BlockState state = planned.getBlockState(pos);
                if (CopiedBlocks.isTwoHigh(state)) {
                    continue; // these already belong together
                }
                BlockState connected = Block.updateFromNeighbourShapes(state, planned, pos);
                if (connected.isAir()) { // it would break
                    planned.remove(pos);
                    iterator.remove();
                    changed = true;
                } else if (connected != state) {
                    planned.put(pos, connected);
                    changed = true;
                }
            }
        }
        Map<BlockPos, BlockState> result = new LinkedHashMap<>();
        for (BlockPos pos : order) {
            BlockState state = planned.getBlockState(pos);
            if (!CopiedBlocks.looksSame(state, level.getBlockState(pos))) {
                result.put(pos, state);
            }
        }
        return result;
    }

    private static boolean isFree(PlannedLevel level, BlockPos pos) {
        return !level.isOutsideBuildHeight(pos) && !level.isPlanned(pos) && level.getBlockState(pos).canBeReplaced();
    }

    private static void put(PlannedLevel planned, BlockPos pos, BlockState state) {
        planned.put(pos, state);
        if (CopiedBlocks.isTwoHigh(state)) {
            planned.put(pos.above(), CopiedBlocks.withWaterAt(CopiedBlocks.upperHalf(state), planned, pos.above()));
        }
    }

    @Override
    BlockPlan plan(Player player, InteractionHand hand, ItemStack tool, BlockHitResult hit, List<BlockPos> targets) {
        return BlockPlan.copy(predict(player.level(), tool, targets));
    }

    @Override
    public Set<ResourceLocation> blocksFromAnywhere(ItemStack tool) {
        CapturedRegion source = tool.get(ModDataComponents.ARRAY_SOURCE);
        return source == null ? Set.of() : source.blocks().values().stream().map(CopiedBlocks::itemId).collect(Collectors.toSet());
    }

    @Override
    protected void onNoTargets(Player player, ItemStack tool) {
        player.displayClientMessage(Component.translatable(action(tool) == GadgetAction.EXCHANGE
                ? nothingToSwap(tool)
                : "message.palettegadgets.array.nothing_to_build"), true);
    }

    @Override
    public Component pickHint() {
        return Component.translatable("tooltip.palettegadgets.array.set_points");
    }

    @Override
    protected void addDetails(ItemStack tool, List<Component> lines) {
        ArraySettings settings = GadgetSettings.of(tool).array();
        lines.add(Component.translatable(settings.originalCounts() ? "tooltip.palettegadgets.array.copies_with_original"
                : "tooltip.palettegadgets.array.copies", settings.copies(), settings.startAngle()).withStyle(ChatFormatting.GRAY));
        lines.add(Component.translatable(settings.exchange() ? "tooltip.palettegadgets.exchange" : "tooltip.palettegadgets.place")
                .withStyle(ChatFormatting.GRAY));
        CapturedRegion source = tool.get(ModDataComponents.ARRAY_SOURCE);
        if (source != null) {
            lines.add(Component.translatable("tooltip.palettegadgets.array.source", String.format("%,d", source.blocks().size()))
                    .withStyle(ChatFormatting.GOLD));
        }
        GlobalPos center = tool.get(ModDataComponents.RING_CENTER);
        if (center != null) {
            lines.add(Component.translatable("tooltip.palettegadgets.ring.center", center.pos().toShortString()).withStyle(ChatFormatting.GOLD));
        }
    }
}
