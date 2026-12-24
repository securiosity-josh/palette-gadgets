package com.joshuaberry.palettegadgets.placement;

import java.util.List;
import java.util.Optional;

import com.joshuaberry.palettegadgets.undo.Change;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.stats.Stats;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.Property;
import net.minecraft.world.level.block.state.properties.SlabType;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.Tags;
import net.neoforged.neoforge.common.util.BlockSnapshot;
import net.neoforged.neoforge.event.EventHooks;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.items.ItemHandlerHelper;
import net.neoforged.neoforge.items.wrapper.PlayerMainInvWrapper;
import net.neoforged.neoforge.items.wrapper.RangedWrapper;

/** Swaps single existing blocks for others on behalf of a player. The checks work on both sides; exchanging is server only. */
public final class BlockExchanger {
    /** Kept when both the old and new block have them, so stairs swapped for other stairs still face the same way. */
    private static final List<Property<?>> KEPT_PROPERTIES = List.of(
            BlockStateProperties.FACING, BlockStateProperties.HORIZONTAL_FACING,
            BlockStateProperties.AXIS, BlockStateProperties.HORIZONTAL_AXIS,
            BlockStateProperties.HALF, BlockStateProperties.SLAB_TYPE, BlockStateProperties.WATERLOGGED);

    private BlockExchanger() {}

    /**
     * Whether the player may swap the block here. Refuses unbreakable blocks, anything that stores data (chests,
     * machines), and blocks that are not part of a build's surface, like plants, torches and doors.
     *
     * @param fluids whether water and lava may be swapped too
     */
    public static boolean canExchangeAt(Level level, Player player, BlockPos pos, boolean fluids) {
        BlockState state = level.getBlockState(pos);
        if (state.getBlock() instanceof LiquidBlock) {
            return fluids && level.isInWorldBounds(pos) && level.mayInteract(player, pos);
        }
        return level.isInWorldBounds(pos)
                && level.mayInteract(player, pos)
                && !state.canBeReplaced()
                && state.getDestroySpeed(level, pos) >= 0 // negative means unbreakable, like bedrock
                && !state.is(Tags.Blocks.RELOCATION_NOT_SUPPORTED) // how other mods mark blocks that must not be moved
                && isBuildingBlock(level, pos, state);
    }

    /** Whether the side of the block can be seen, i.e. it isn't covered by a solid block. */
    public static boolean isExposed(Level level, BlockPos pos, Direction side) {
        BlockPos neighbour = pos.relative(side);
        return !level.getBlockState(neighbour).isSolidRender(level, neighbour);
    }

    private static boolean isBuildingBlock(Level level, BlockPos pos, BlockState state) {
        return !state.hasBlockEntity()
                && !state.getCollisionShape(level, pos).isEmpty()
                // Blocks made of two parts, where swapping one would break the other.
                && !state.hasProperty(BlockStateProperties.DOUBLE_BLOCK_HALF)
                && !state.is(Blocks.PISTON_HEAD)
                && !(state.hasProperty(BlockStateProperties.EXTENDED) && state.getValue(BlockStateProperties.EXTENDED));
    }

    /** What the block here would become, or empty if it can't be swapped. Works on both sides and changes nothing. */
    public static Optional<BlockState> stateAfter(Level level, Player player, InteractionHand hand, ItemStack stack,
            BlockHitResult clicked, BlockPos pos) {
        BlockState oldState = level.getBlockState(pos);
        if (!(stack.getItem() instanceof BlockItem blockItem) || oldState.is(blockItem.getBlock())
                || !canExchangeAt(level, player, pos, true)) { // the tool has already checked its fluids setting
            return Optional.empty();
        }
        return Optional.ofNullable(stateFor(level, player, hand, stack, blockItem.getBlock(), clicked, pos, oldState));
    }

    /**
     * Swaps one block. Outside creative mode this uses up one item and gives the player what mining the old block
     * with an unenchanted pickaxe would.
     *
     * @return what changed, or empty if nothing did: it already is the new block, the new block can't go there, or
     *         another mod protects the area. Nothing is used up in those cases.
     */
    public static Optional<Change> exchange(ServerLevel level, Player player, InteractionHand hand, ItemStack stack,
            BlockHitResult clicked, BlockPos pos) {
        Optional<BlockState> after = stateAfter(level, player, hand, stack, clicked, pos);
        if (after.isEmpty()) {
            return Optional.empty();
        }
        BlockState oldState = level.getBlockState(pos);
        BlockState newState = after.get();

        Optional<List<ItemStack>> replaced = replace(level, player, clicked.getDirection(), pos, oldState, newState);
        if (replaced.isEmpty()) {
            return Optional.empty();
        }
        List<ItemStack> drops = replaced.get();

        newState.getBlock().setPlacedBy(level, pos, newState, player, stack);
        level.gameEvent(GameEvent.BLOCK_CHANGE, pos, GameEvent.Context.of(player, newState));
        Item item = stack.getItem();
        ItemStack spent = player.hasInfiniteMaterials() ? ItemStack.EMPTY : stack.copyWithCount(1);
        // Copies, because handing out the drops merges them into other stacks.
        List<ItemStack> gained = drops.stream().map(ItemStack::copy).toList();
        stack.consume(1, player); // does nothing in creative mode
        player.awardStat(Stats.ITEM_USED.get(item));
        drops.forEach(drop -> giveDrop(player, drop));
        return Optional.of(new Change(pos, clicked.getDirection(), oldState, newState, spent, gained));
    }

    /**
     * Swaps a block for exactly this one, keeping nothing of the old block's direction. Gives the player the drops, but doesn't use
     * up any items.
     *
     * @return what changed, or empty if it can't go here or another mod protects the area
     */
    public static Optional<Change> exchangeState(ServerLevel level, Player player, BlockState planned, Direction side, BlockPos pos) {
        BlockState oldState = level.getBlockState(pos);
        BlockState newState = Block.updateFromNeighbourShapes(planned, level, pos);
        if (newState == oldState || !canExchangeAt(level, player, pos, true) || !fits(level, player, pos, newState)) {
            return Optional.empty();
        }
        return replace(level, player, side, pos, oldState, newState).map(drops -> {
            level.gameEvent(GameEvent.BLOCK_CHANGE, pos, GameEvent.Context.of(player, newState));
            player.awardStat(Stats.ITEM_USED.get(newState.getBlock().asItem()));
            List<ItemStack> gained = drops.stream().map(ItemStack::copy).toList();
            drops.forEach(drop -> giveDrop(player, drop));
            return new Change(pos, side, oldState, newState, ItemStack.EMPTY, gained);
        });
    }

    /** Changes the block if other mods allow it. Returns what the old one drops, which the player hasn't been given yet. */
    private static Optional<List<ItemStack>> replace(ServerLevel level, Player player, Direction side, BlockPos pos, BlockState oldState, BlockState newState) {
        // Claim mods listen for breaking and placing separately, so ask about both. This is the breaking half.
        if (NeoForge.EVENT_BUS.post(new BlockEvent.BreakEvent(level, pos, oldState, player)).isCanceled()) {
            return Optional.empty();
        }
        // Work out the drops while the old block is still there.
        List<ItemStack> drops = player.hasInfiniteMaterials() || !level.getGameRules().getBoolean(GameRules.RULE_DOBLOCKDROPS)
                ? List.of()
                : Block.getDrops(oldState, level, pos, null, player, new ItemStack(Items.NETHERITE_PICKAXE));
        return swap(level, player, side, pos, oldState, newState) ? Optional.of(drops) : Optional.empty();
    }

    /** Puts back what was there before a change, asking other mods first. Doesn't touch the player's items. */
    public static boolean restore(ServerLevel level, Player player, Change change) {
        BlockPos pos = change.pos();
        BlockState now = level.getBlockState(pos);
        if (!level.mayInteract(player, pos)
                || NeoForge.EVENT_BUS.post(new BlockEvent.BreakEvent(level, pos, now, player)).isCanceled()) {
            return false;
        }
        // The neighbours may have changed since, so update connections. This can give air if it lost its support.
        BlockState before = Block.updateFromNeighbourShapes(change.before(), level, pos);
        return before.isAir()
                ? level.setBlock(pos, before, Block.UPDATE_ALL)
                : swap(level, player, change.side(), pos, now, before);
    }

    /** Returns how the new block should be placed, or null if it can't go here. */
    private static BlockState stateFor(Level level, Player player, InteractionHand hand, ItemStack stack,
            Block block, BlockHitResult clicked, BlockPos pos, BlockState oldState) {
        BlockHitResult hit = BlockPlacer.shiftHit(clicked, pos);
        BlockState state = block.getStateForPlacement(new ReplacingContext(level, player, hand, stack, hit));
        if (state == null || !block.isEnabled(level.enabledFeatures())) {
            return null;
        }
        for (Property<?> property : KEPT_PROPERTIES) {
            state = copyProperty(oldState, state, property);
        }
        // Lets blocks such as fences and stairs connect to their neighbours.
        state = Block.updateFromNeighbourShapes(state, level, pos);
        return fits(level, player, pos, state) ? state : null;
    }

    private static boolean fits(Level level, Player player, BlockPos pos, BlockState state) {
        return isBuildingBlock(level, pos, state)
                && state.canSurvive(level, pos)
                && level.isUnobstructed(state, pos, CollisionContext.of(player));
    }

    private static <T extends Comparable<T>> BlockState copyProperty(BlockState from, BlockState to, Property<T> property) {
        // A double slab costs two items, so don't create one for the price of one.
        if (!from.hasProperty(property) || !to.hasProperty(property) || from.getValue(property) == SlabType.DOUBLE) {
            return to;
        }
        return to.setValue(property, from.getValue(property));
    }

    /**
     * Changes the block, letting other mods cancel it. While captureBlockSnapshots is on, NeoForge holds back all
     * side effects of a block change (updating clients, redstone and neighbours), so it can be undone without a trace.
     * NeoForge does the same around normal block placement, in CommonHooks.onPlaceItemIntoWorld.
     */
    static boolean swap(ServerLevel level, Player player, Direction side, BlockPos pos, BlockState oldState, BlockState newState) {
        boolean wasCapturing = level.captureBlockSnapshots;
        int alreadyCaptured = level.capturedBlockSnapshots.size();
        try {
            level.captureBlockSnapshots = true;
            boolean changed = level.setBlock(pos, newState, Block.UPDATE_ALL_IMMEDIATE);
            level.captureBlockSnapshots = false;
            if (!changed) {
                return false;
            }
            // Take our snapshot off the list, or NeoForge would handle it a second time after the tool is done.
            BlockSnapshot snapshot = level.capturedBlockSnapshots.remove(alreadyCaptured);

            if (EventHooks.onBlockPlace(player, snapshot, side)) { // true means cancelled
                level.restoringBlockSnapshots = true;
                snapshot.restore(snapshot.getFlags());
                level.restoringBlockSnapshots = false;
                return false;
            }
            newState.onPlace(level, pos, oldState, false);
            level.markAndNotifyBlock(pos, level.getChunkAt(pos), oldState, newState, snapshot.getFlags(), Block.UPDATE_LIMIT);
            return true;
        } finally {
            level.captureBlockSnapshots = wasCapturing;
        }
    }

    /**
     * Fills carried storage that already has this item first, then the inventory, and drops the rest.
     *
     * <p>Skips the hotbar on purpose: a drop landing there would become part of the palette, so swapping out stone would
     * start placing cobblestone.
     */
    private static void giveDrop(Player player, ItemStack drop) {
        var mainInventory = new RangedWrapper(
                new PlayerMainInvWrapper(player.getInventory()), Inventory.getSelectionSize(), Inventory.INVENTORY_SIZE);
        ItemStack leftover = ItemHandlerHelper.insertItemStacked(mainInventory, CarriedStorage.insert(player, drop), false);
        if (!leftover.isEmpty()) {
            player.drop(leftover, false);
        }
    }

    /** Tells blocks they are being placed at the clicked position itself, although it is not empty. */
    private static final class ReplacingContext extends BlockPlaceContext {
        ReplacingContext(Level level, Player player, InteractionHand hand, ItemStack stack, BlockHitResult hit) {
            super(level, player, hand, stack, hit);
            this.replaceClicked = true;
        }
    }
}
