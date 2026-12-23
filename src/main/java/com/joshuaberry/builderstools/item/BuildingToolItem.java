package com.joshuaberry.builderstools.item;

import java.util.List;
import java.util.function.Predicate;

import com.joshuaberry.builderstools.Config;
import com.joshuaberry.builderstools.area.BuildMode;
import com.joshuaberry.builderstools.area.BuildShape;
import com.joshuaberry.builderstools.area.FlatArea;
import com.joshuaberry.builderstools.placement.BlockPlacer;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.BlockHitResult;

/** Places new blocks against the clicked face, in the shape of the chosen {@link BuildMode}. */
public class BuildingToolItem extends PaletteToolItem {
    public BuildingToolItem(Properties properties) {
        super(properties);
    }

    @Override
    public ToolAction action(ItemStack tool) {
        return ToolAction.BUILD;
    }

    /**
     * Moves the hit to where a normal block would go: against the clicked face, or into the clicked block itself if
     * that is replaceable, like tall grass.
     */
    @Override
    protected BlockHitResult adjustHit(Level level, Player player, InteractionHand hand, ItemStack tool, BlockHitResult hit) {
        return hit.withPosition(new BlockPlaceContext(level, player, hand, tool, hit).getClickedPos());
    }

    @Override
    public List<BlockPos> findTargets(Level level, Player player, InteractionHand hand, ItemStack tool, BlockHitResult hit) {
        ToolSettings settings = ToolSettings.of(tool);
        BlockPos start = hit.getBlockPos();
        Direction side = hit.getDirection();
        if (settings.mode() == BuildMode.SURFACE) {
            return findSurface(level, player, start, side, settings);
        }
        return BuildShape.positions(settings.mode(), start, side, player.getDirection(), player.getBoundingBox(),
                settings.area(), Config.toolRange()).stream()
                .filter(pos -> BlockPlacer.canPlaceAt(level, player, pos))
                .toList();
    }

    /** The free positions on top of blocks like the clicked one, where "top" is the clicked side. */
    private static List<BlockPos> findSurface(Level level, Player player, BlockPos start, Direction side, ToolSettings settings) {
        BlockState clicked = level.getBlockState(start.relative(side.getOpposite()));
        // When aiming at a fluid, the start is inside it. Then the surface is the fluid's own.
        FluidState fluid = settings.fluids() ? level.getFluidState(start) : Fluids.EMPTY.defaultFluidState();
        Predicate<BlockPos> covers = pos -> {
            if (!fluid.isEmpty()) {
                return BlockPlacer.canPlaceAt(level, player, pos) && (settings.fuzzy()
                        ? !level.getFluidState(pos).isEmpty()
                        : level.getFluidState(pos).getType().isSame(fluid.getType()));
            }
            BlockState below = level.getBlockState(pos.relative(side.getOpposite()));
            return BlockPlacer.canPlaceAt(level, player, pos)
                    && !below.canBeReplaced() // air and plants are not a surface
                    && (settings.fuzzy() || below.is(clicked.getBlock()));
        };
        return settings.connected()
                ? FlatArea.connected(start, side.getAxis(), settings.area(), covers)
                : FlatArea.square(start, side.getAxis(), settings.area()).stream().filter(covers).toList();
    }
}
