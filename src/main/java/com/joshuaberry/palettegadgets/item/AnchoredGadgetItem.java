package com.joshuaberry.palettegadgets.item;

import java.util.List;
import java.util.Optional;
import java.util.function.Predicate;

import com.joshuaberry.palettegadgets.Config;
import com.joshuaberry.palettegadgets.area.ConnectedBlocks;
import com.joshuaberry.palettegadgets.placement.BlockExchanger;
import com.joshuaberry.palettegadgets.placement.BlockPlacer;
import com.joshuaberry.palettegadgets.registry.ModDataComponents;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/**
 * A tool whose shape stays where the player has set it, with sneak + right-click. Where you aim doesn't matter for the
 * shape, so it also works when pointing at the sky. These shapes can be big, so they are built slowly, and only if the player
 * has everything for the whole thing.
 */
public abstract class AnchoredGadgetItem extends PaletteGadgetItem {
    protected AnchoredGadgetItem(Properties properties) {
        // On is awkward here, because then you have to click a block that is part of the shape.
        super(properties.component(ModDataComponents.CONNECTED.get(), false));
    }

    /** Explains which point still has to be set, or what else is missing. */
    protected abstract Optional<Component> findMissing(Level level, ItemStack tool);

    /** The box around the shape, if it has been set in this dimension. */
    public abstract Optional<BoundingBox> bounds(Level level, ItemStack tool);

    /** The message for when the shape is out of range. It may be out of sight too, so it should say how to move it. */
    protected abstract Component tooFar(int distance);

    /** Every position of the shape, whatever is there now. Only called when there are {@link #bounds}. */
    protected abstract List<BlockPos> positions(Level level, ItemStack tool);

    /** Last chance to leave out or reorder the positions that would be changed. */
    protected List<BlockPos> refineTargets(Level level, ItemStack tool, List<BlockPos> targets) {
        return targets;
    }

    @Override
    protected boolean needsTarget() {
        return false;
    }

    @Override
    protected boolean mustFinish() {
        return true;
    }

    @Override
    protected int maxBlocks() {
        return Config.shapeMaxBlocks();
    }

    @Override
    protected int ticksFor(ItemStack tool, int blocks) {
        return Math.max(super.ticksFor(tool, blocks), Math.ceilDiv(blocks, Config.shapeBlocksPerTick()));
    }

    @Override
    protected Optional<Component> findProblem(Level level, Player player, ItemStack tool, BlockHitResult clicked) {
        Optional<Component> missing = findMissing(level, tool);
        if (missing.isPresent()) {
            return missing;
        }
        BoundingBox box = bounds(level, tool).orElseThrow();
        double range = Config.toolRange();
        double distance = Math.sqrt(AABB.of(box).distanceToSqr(player.position()));
        if (distance > range || !level.hasChunksAt(box.minX(), box.minZ(), box.maxX(), box.maxZ())) {
            return Optional.of(tooFar(Mth.ceil(distance)));
        }
        GadgetSettings settings = GadgetSettings.of(tool);
        if (action(tool) == GadgetAction.EXCHANGE && clicked.getType() == HitResult.Type.MISS && (!settings.fuzzy() || settings.connected())) {
            return Optional.of(Component.translatable("message.palettegadgets.aim_at_block"));
        }
        return Optional.empty();
    }

    /** New blocks go in as if you clicked the floor under each one, so where you aim doesn't turn logs or stairs. */
    @Override
    protected BlockHitResult adjustHit(Level level, Player player, InteractionHand hand, ItemStack tool, BlockHitResult hit) {
        return action(tool) == GadgetAction.EXCHANGE ? hit : bounds(level, tool)
                .map(box -> new BlockPos(box.minX(), box.minY(), box.minZ()))
                .map(corner -> new BlockHitResult(Vec3.atBottomCenterOf(corner), Direction.UP, corner, false))
                .orElse(hit);
    }

    @Override
    public final List<BlockPos> findTargets(Level level, Player player, InteractionHand hand, ItemStack tool, BlockHitResult hit) {
        if (bounds(level, tool).isEmpty()) {
            return List.of();
        }
        GadgetSettings settings = GadgetSettings.of(tool);
        Block clicked = level.getBlockState(hit.getBlockPos()).getBlock();
        boolean exchange = action(tool) == GadgetAction.EXCHANGE;
        Predicate<BlockPos> matches = !exchange
                ? pos -> BlockPlacer.canPlaceAt(level, player, pos)
                : pos -> (settings.fuzzy() || level.getBlockState(pos).is(clicked))
                        && BlockExchanger.canExchangeAt(level, player, pos, settings.fluids())
                        && isExposed(level, pos);
        List<BlockPos> targets = positions(level, tool).stream().filter(matches).toList();
        return refineTargets(level, tool, exchange && settings.connected() ? ConnectedBlocks.from(hit.getBlockPos(), targets) : targets);
    }

    /** The message for when an exchange finds nothing, which is often because Fuzzy is off. */
    protected static String nothingToSwap(ItemStack tool) {
        return GadgetSettings.of(tool).fuzzy() ? "message.palettegadgets.nothing_to_swap" : "message.palettegadgets.nothing_to_swap.fuzzy_off";
    }

    /** There is no clicked side to go by, so being visible from any side counts. */
    private static boolean isExposed(Level level, BlockPos pos) {
        for (Direction side : Direction.values()) {
            if (BlockExchanger.isExposed(level, pos, side)) {
                return true;
            }
        }
        return false;
    }

    /** These shapes can be far too big to outline every block, so the client draws only the outside, in its own way. */
    @Override
    public List<BlockPos> previewTargets(Player player, InteractionHand hand, ItemStack tool) {
        return player.isSecondaryUseActive() ? super.previewTargets(player, hand, tool) : List.of();
    }

    /**
     * What a click would do right now, for showing on screen.
     *
     * @param blocks  how many blocks would be placed or swapped
     * @param needs   how many of each block that takes
     * @param plan    which block goes where
     * @param problem why it wouldn't work, if so
     * @param only    the only type of block that would be swapped, if Fuzzy is off
     */
    public record Forecast(int blocks, List<BlockPlan.Need> needs, BlockPlan plan, Optional<Component> problem, Optional<Component> only) {}

    /** Goes through the whole shape, so don't call this every frame. */
    public Forecast forecast(Player player, InteractionHand hand, ItemStack tool) {
        Level level = player.level();
        BlockHitResult aimed = aim(player, tool);
        Optional<Component> problem = findProblem(level, player, tool, aimed);
        if (problem.isPresent()) {
            return new Forecast(0, List.of(), BlockPlan.NONE, problem, Optional.empty());
        }
        Optional<Component> only = action(tool) == GadgetAction.EXCHANGE && !GadgetSettings.of(tool).fuzzy()
                ? Optional.of(level.getBlockState(aimed.getBlockPos()).getBlock().getName()) : Optional.empty();
        BlockHitResult hit = adjustHit(level, player, hand, tool, aimed);
        List<BlockPos> targets = findTargets(level, player, hand, tool, hit);
        if (targets.size() > maxBlocks()) { // refused whatever the blocks are, so save the work of choosing them
            return new Forecast(targets.size(), List.of(), BlockPlan.NONE, findShortage(player, tool, targets, BlockPlan.NONE), only);
        }
        BlockPlan plan = plan(player, hand, tool, hit, targets);
        return new Forecast(targets.size(), plan.needs(player), plan, findShortage(player, tool, targets, plan), only);
    }
}
