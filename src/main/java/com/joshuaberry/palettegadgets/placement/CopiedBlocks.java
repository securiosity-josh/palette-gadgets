package com.joshuaberry.palettegadgets.placement;

import java.util.Optional;
import java.util.Set;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.SolidBucketItem;
import net.minecraft.world.item.StandingAndWallBlockItem;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.MultifaceBlock;
import net.minecraft.world.level.block.VineBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.block.state.properties.Property;
import net.minecraft.world.level.block.state.properties.SlabType;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.common.Tags;

/**
 * Decides what may be copied from an existing build, and what it costs. The rule is that a copy may never be worth more than
 * the items paid for it, or players could multiply items.
 */
public final class CopiedBlocks {
    /** Only change how a block looks or stands. Directions and axes are kept too, whatever they are called. */
    private static final Set<Property<?>> KEPT = Set.of(
            BlockStateProperties.HALF, BlockStateProperties.STAIRS_SHAPE, BlockStateProperties.SLAB_TYPE, BlockStateProperties.DOUBLE_BLOCK_HALF,
            BlockStateProperties.DOOR_HINGE, BlockStateProperties.OPEN, BlockStateProperties.IN_WALL, BlockStateProperties.ATTACH_FACE,
            BlockStateProperties.HANGING, BlockStateProperties.BOTTOM, BlockStateProperties.STABILITY_DISTANCE,
            BlockStateProperties.UP, BlockStateProperties.DOWN, BlockStateProperties.NORTH, BlockStateProperties.EAST,
            BlockStateProperties.SOUTH, BlockStateProperties.WEST,
            BlockStateProperties.NORTH_WALL, BlockStateProperties.EAST_WALL, BlockStateProperties.SOUTH_WALL, BlockStateProperties.WEST_WALL,
            BlockStateProperties.NORTH_REDSTONE, BlockStateProperties.EAST_REDSTONE, BlockStateProperties.SOUTH_REDSTONE, BlockStateProperties.WEST_REDSTONE,
            BlockStateProperties.RAIL_SHAPE, BlockStateProperties.RAIL_SHAPE_STRAIGHT, BlockStateProperties.ROTATION_16,
            BlockStateProperties.DELAY, BlockStateProperties.NOTE,
            // These four are amounts, which cost() charges for.
            BlockStateProperties.CANDLES, BlockStateProperties.LAYERS, BlockStateProperties.PICKLES, BlockStateProperties.FLOWER_AMOUNT);

    private CopiedBlocks() {}

    /**
     * The block as it may be copied, or empty if it can't be. Everything that isn't known to be harmless goes back to how a newly
     * placed block starts out: grown crops, cave vines with berries, water inside a block, and properties only a mod knows about.
     *
     * <p>Left out completely are blocks that store data, so nothing in them can be copied, blocks that can't be broken or have no
     * item of their own, such as a filled cauldron, and fluids.
     */
    public static Optional<BlockState> clean(BlockState state) {
        Block block = state.getBlock();
        if (state.isAir() || state.hasBlockEntity() || itemOf(block).isEmpty() || state.is(Tags.Blocks.RELOCATION_NOT_SUPPORTED)
                || state.getDestroySpeed(EmptyBlockGetter.INSTANCE, BlockPos.ZERO) < 0
                || !state.getFluidState().isEmpty() && !state.hasProperty(BlockStateProperties.WATERLOGGED)) {
            return Optional.empty();
        }
        BlockState cleaned = block.defaultBlockState();
        for (Property<?> property : state.getProperties()) {
            if (KEPT.contains(property) || property.getValueClass() == Direction.class || property.getValueClass() == Direction.Axis.class) {
                cleaned = copy(state, cleaned, property);
            }
        }
        if (cleaned.hasProperty(BlockStateProperties.PERSISTENT)) { // leaves placed by hand never wither
            cleaned = cleaned.setValue(BlockStateProperties.PERSISTENT, true);
        }
        // Some blocks only store things in some of their states, so going back to a new one could add that.
        return cleaned.hasBlockEntity() ? Optional.empty() : Optional.of(cleaned);
    }

    private static <T extends Comparable<T>> BlockState copy(BlockState from, BlockState to, Property<T> property) {
        return to.setValue(property, from.getValue(property));
    }

    /** The item that places this very block. Some blocks belong to the item of another, like a water cauldron to the cauldron. */
    private static Optional<BlockItem> itemOf(Block block) {
        // Buckets of powder snow are left out, because placing one by hand gives the bucket back.
        return block.asItem() instanceof BlockItem item && !(item instanceof SolidBucketItem) && (item.getBlock() == block || item instanceof StandingAndWallBlockItem)
                ? Optional.of(item) : Optional.empty();
    }

    /** Whether there is nothing worth changing. Ignores what blocks change by themselves, such as leaves counting how far the log is. */
    public static boolean looksSame(BlockState first, BlockState second) {
        return first == second || first.is(second.getBlock()) && clean(first).equals(clean(second));
    }

    public static ResourceLocation itemId(BlockState state) {
        return BuiltInRegistries.ITEM.getKey(state.getBlock().asItem());
    }

    /** How many items this takes, which is how many it drops. */
    public static int cost(BlockState state) {
        if (state.getOptionalValue(BlockStateProperties.SLAB_TYPE).orElse(null) == SlabType.DOUBLE) {
            return 2;
        }
        for (var amount : Set.of(BlockStateProperties.CANDLES, BlockStateProperties.LAYERS, BlockStateProperties.PICKLES, BlockStateProperties.FLOWER_AMOUNT)) {
            if (state.hasProperty(amount)) {
                return state.getValue(amount);
            }
        }
        if (state.getBlock() instanceof MultifaceBlock || state.getBlock() instanceof VineBlock) { // one for each side it is on
            return Math.max(1, (int) state.getProperties().stream()
                    .filter(property -> BlockStateProperties.WATERLOGGED != property && Boolean.TRUE.equals(state.getValue(property))).count());
        }
        return 1;
    }

    /** Building material, as opposed to things like plants, torches and doors. */
    public static boolean isSolid(BlockState state) {
        return !state.getCollisionShape(EmptyBlockGetter.INSTANCE, BlockPos.ZERO).isEmpty() && !isTwoHigh(state);
    }

    /** Doors and tall plants. Only the lower half is copied, and the upper one comes with it, as when placing by hand. */
    public static boolean isTwoHigh(BlockState state) {
        return state.hasProperty(BlockStateProperties.DOUBLE_BLOCK_HALF);
    }

    public static BlockState upperHalf(BlockState lower) {
        return lower.setValue(BlockStateProperties.DOUBLE_BLOCK_HALF, DoubleBlockHalf.UPPER);
    }

    /** Holds water only if there is water at its new position already. */
    public static BlockState withWaterAt(BlockState state, BlockGetter level, BlockPos pos) {
        return state.hasProperty(BlockStateProperties.WATERLOGGED)
                ? state.setValue(BlockStateProperties.WATERLOGGED, level.getFluidState(pos).getType() == Fluids.WATER) : state;
    }
}
