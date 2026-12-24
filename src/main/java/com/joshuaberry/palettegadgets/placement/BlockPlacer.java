package com.joshuaberry.palettegadgets.placement;

import java.util.List;
import java.util.Optional;

import com.joshuaberry.palettegadgets.undo.Change;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.stats.Stats;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;

/** Places single blocks on behalf of a player. Server only: the client is told about the changes by the server. */
public final class BlockPlacer {
    private BlockPlacer() {}

    /** Whether the player may build here and the position holds air or something replaceable, like grass or water. */
    public static boolean canPlaceAt(Level level, Player player, BlockPos pos) {
        // mayInteract covers spawn protection and the world border.
        return level.isInWorldBounds(pos) && level.mayInteract(player, pos) && level.getBlockState(pos).canBeReplaced();
    }

    /** The same click, moved to another block. */
    static BlockHitResult shiftHit(BlockHitResult hit, BlockPos target) {
        BlockPos from = hit.getBlockPos();
        return new BlockHitResult(
                hit.getLocation().add(target.getX() - from.getX(), target.getY() - from.getY(), target.getZ() - from.getZ()),
                hit.getDirection(), target, false);
    }

    /** How a block from the stack would look here, or empty if it can't be placed. Works on both sides and changes nothing. */
    public static Optional<BlockState> stateAfter(Level level, Player player, InteractionHand hand, ItemStack stack,
            BlockHitResult hit, BlockPos target) {
        if (!(stack.getItem() instanceof BlockItem item) || !canPlaceAt(level, player, target)) {
            return Optional.empty();
        }
        BlockPlaceContext context = new BlockPlaceContext(level, player, hand, stack, shiftHit(hit, target));
        if (!context.replacingClickedOnBlock()) {
            return Optional.empty();
        }
        return Optional.ofNullable(item.updatePlacementContext(context))
                .map(item.getBlock()::getStateForPlacement)
                .filter(state -> state.canSurvive(level, target) && level.isUnobstructed(state, target, CollisionContext.of(player)));
    }

    /**
     * Places one block from the stack at the target and, outside creative mode, uses up one item.
     *
     * @param hit    the click, with its position set to where a normal block would go
     * @param target where to place this block
     * @return what changed, or empty if nothing was placed. It can fail if, for example, an entity is in the way, the block needs
     *         support (like a torch), or another mod protects the area.
     */
    public static Optional<Change> place(Level level, Player player, InteractionHand hand, ItemStack stack,
            BlockHitResult hit, BlockPos target) {
        if (!canPlaceAt(level, player, target)) {
            return Optional.empty();
        }

        // Pretend the player clicked the same spot, shifted over to the target. Keeping the exact spot matters
        // because slabs and stairs use it to choose between their top and bottom half.
        BlockHitResult shifted = shiftHit(hit, target);

        // Some blocks have their own rules (deep snow counts as solid). If this says no, vanilla would place the
        // block next to the target instead of in it, so stop here.
        if (!new BlockPlaceContext(level, player, hand, stack, shifted).replacingClickedOnBlock()) {
            return Optional.empty();
        }

        BlockState before = level.getBlockState(target);
        int held = stack.getCount();
        ItemStack one = stack.copyWithCount(1);
        // NeoForge: call useOn on the ItemStack, not on its Item. The ItemStack version fires the events that claim
        // and protection mods listen to. If one cancels, NeoForge undoes the block and refunds this stack.
        if (!stack.useOn(new UseOnContext(level, player, hand, stack, shifted)).consumesAction()) {
            return Optional.empty();
        }
        // Some items report success without placing anything: berries when they get eaten instead, or Create's display links,
        // which first want to be linked to something. And a few place a block without being used up. So go by what really
        // happened, or undo would give back an item that was never spent.
        BlockState after = level.getBlockState(target);
        if (after.equals(before)) {
            return Optional.empty();
        }
        ItemStack spent = !player.hasInfiniteMaterials() && stack.getCount() < held ? one : ItemStack.EMPTY;
        return Optional.of(new Change(target, hit.getDirection(), before, after, spent, List.of()));
    }

    /**
     * Places a block exactly as given, instead of the way the player's click would turn it. Doors and tall plants are given by
     * their lower half and get their upper one too. Doesn't use up any items.
     *
     * @return what changed, or empty if it can't go here or another mod protects the area
     */
    public static Optional<Change> placeState(ServerLevel level, Player player, BlockState planned, Direction side, BlockPos pos) {
        boolean twoHigh = CopiedBlocks.isTwoHigh(planned);
        if (!canPlaceAt(level, player, pos) || twoHigh && !canPlaceAt(level, player, pos.above())) {
            return Optional.empty();
        }
        // Not all neighbours may be there yet. When they come, they connect this block to them. A door's lower half would vanish
        // here, because its upper half is missing.
        BlockState before = level.getBlockState(pos);
        BlockState state = twoHigh ? planned : Block.updateFromNeighbourShapes(planned, level, pos);
        if (state.isAir() || !state.canSurvive(level, pos) || !level.isUnobstructed(state, pos, CollisionContext.of(player))
                || !BlockExchanger.swap(level, player, side, pos, before, state)) {
            return Optional.empty();
        }
        if (twoHigh) {
            BlockPos above = pos.above();
            BlockState upper = CopiedBlocks.withWaterAt(CopiedBlocks.upperHalf(state), level, above);
            if (!BlockExchanger.swap(level, player, side, above, level.getBlockState(above), upper)) {
                level.setBlock(pos, before, Block.UPDATE_ALL | Block.UPDATE_SUPPRESS_DROPS); // protected, so take back the lower half
                return Optional.empty();
            }
        }
        player.awardStat(Stats.ITEM_USED.get(state.getBlock().asItem()));
        level.gameEvent(GameEvent.BLOCK_PLACE, pos, GameEvent.Context.of(player, state));
        return Optional.of(new Change(pos, side, before, state, ItemStack.EMPTY, List.of()));
    }
}
