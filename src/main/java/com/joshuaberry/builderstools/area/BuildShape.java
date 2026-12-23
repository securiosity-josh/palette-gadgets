package com.joshuaberry.builderstools.area;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Vec3i;
import net.minecraft.world.phys.AABB;

/** Works out the positions for each {@link BuildMode}. Only does geometry: it never looks at or changes the world. */
public final class BuildShape {
    private BuildShape() {}

    /**
     * @param start    where a normal block would go
     * @param side     the side that was clicked, pointing away from the clicked block
     * @param facing   the horizontal direction the player is looking
     * @param player   the space the player takes up
     * @param size     side length or length, depending on the mode
     * @param maxToMe  the most blocks {@link BuildMode#TO_ME} may use
     * @return the positions, starting with the closest to the clicked block. SURFACE gives the whole square, because
     *         which blocks it covers depends on the world.
     */
    public static List<BlockPos> positions(BuildMode mode, BlockPos start, Direction side, Direction facing, AABB player,
            int size, int maxToMe) {
        boolean onSide = side.getAxis().isHorizontal();
        return switch (mode) {
            case AREA, SURFACE -> FlatArea.square(start, side.getAxis(), size);
            case GRID -> FlatArea.square(start, side.getAxis(), size).stream()
                    .filter(pos -> isEven(pos.getX() - start.getX()) && isEven(pos.getY() - start.getY()) && isEven(pos.getZ() - start.getZ()))
                    .toList();
            case TO_ME -> line(start, side.getNormal(), Math.clamp(blocksToPlayer(start, side, player), 1, maxToMe));
            // Clicking a side puts the middle of the column there; otherwise it goes up or down from the clicked block.
            case COLUMN -> onSide
                    ? nearestFirst(line(start.below((size - 1) / 2), Direction.UP.getNormal(), size), start)
                    : line(start, side.getNormal(), size);
            case ROW -> line(start, (onSide ? side : facing).getNormal(), size);
            case WALL -> onSide
                    ? FlatArea.square(start, side.getAxis(), size)
                    : squareFrom(start, facing.getAxis(), side, size);
            case FLOOR -> onSide
                    ? squareFrom(start, Direction.Axis.Y, side, size)
                    : FlatArea.square(start, Direction.Axis.Y, size);
            case STAIRS -> {
                // From a side, the stairs come out towards the player's feet. From the top or bottom, they lead away.
                boolean up = onSide ? start.getY() < player.minY : side == Direction.UP;
                yield line(start, (onSide ? side : facing).getNormal().above(up ? 1 : -1), size);
            }
        };
    }

    private static boolean isEven(int distance) {
        return distance % 2 == 0;
    }

    private static List<BlockPos> line(BlockPos start, Vec3i step, int length) {
        List<BlockPos> positions = new ArrayList<>(length);
        for (int i = 0; i < length; i++) {
            positions.add(start.offset(step.multiply(i)));
        }
        return positions;
    }

    /** A square with the start in the middle of one edge, growing in the given direction. */
    private static List<BlockPos> squareFrom(BlockPos start, Direction.Axis normal, Direction grow, int size) {
        // How far FlatArea's squares reach back from their center: one less in the negative direction for even sizes.
        boolean positive = grow.getAxisDirection() == Direction.AxisDirection.POSITIVE;
        BlockPos center = start.relative(grow, positive ? (size - 1) / 2 : size / 2);
        return nearestFirst(FlatArea.square(center, normal, size), start);
    }

    private static List<BlockPos> nearestFirst(List<BlockPos> positions, BlockPos start) {
        return positions.stream().sorted(Comparator.comparingDouble(pos -> pos.distSqr(start))).toList();
    }

    /** How many blocks fit between the clicked side and the player, along the direction the side points. */
    private static int blocksToPlayer(BlockPos start, Direction side, AABB player) {
        Direction.Axis axis = side.getAxis();
        // A tiny allowance, because standing exactly against a block isn't always exact in the numbers.
        return side.getAxisDirection() == Direction.AxisDirection.POSITIVE
                ? (int) Math.floor(player.min(axis) + 1.0E-4) - start.get(axis)
                : start.get(axis) + 1 - (int) Math.ceil(player.max(axis) - 1.0E-4);
    }
}
