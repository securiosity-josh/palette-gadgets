package com.joshuaberry.palettegadgets.area;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Queue;
import java.util.Set;
import java.util.function.Predicate;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;

/** Works out the positions in a flat square. Only does geometry: it never looks at or changes the world. */
public final class FlatArea {
    private FlatArea() {}

    /**
     * @param center the middle of the square. Even sizes have no exact middle, so they reach one block further in the
     *               positive directions (east, up and south)
     * @param normal the axis the square faces along, e.g. Y for a horizontal square
     * @param size   side length
     * @return the positions, closest to the center first, so a tool that runs out of blocks fills the middle first
     */
    public static List<BlockPos> square(BlockPos center, Direction.Axis normal, int size) {
        if (size < 1) {
            throw new IllegalArgumentException("Size must be positive: " + size);
        }
        // Going along the normal is not allowed; the other two axes span the square.
        int x = normal == Direction.Axis.X ? 0 : 1;
        int y = normal == Direction.Axis.Y ? 0 : 1;
        int z = normal == Direction.Axis.Z ? 0 : 1;
        int before = (size - 1) / 2;
        int after = size / 2; // the same as "before" for odd sizes, one more for even sizes

        List<BlockPos> positions = new ArrayList<>(size * size);
        // betweenClosed reuses a single mutable BlockPos, so each one must be copied before it is stored.
        for (BlockPos pos : BlockPos.betweenClosed(
                center.offset(-x * before, -y * before, -z * before), center.offset(x * after, y * after, z * after))) {
            positions.add(pos.immutable());
        }
        positions.sort(Comparator.comparingDouble(pos -> pos.distSqr(center)));
        return positions;
    }

    /**
     * Like {@link #square}, but only the part that can be reached from the center by stepping between matching blocks
     * that share an edge. Touching diagonally at a corner does not count.
     *
     * @param matches which positions may be included and stepped through
     * @return the positions, fewest steps from the center first; empty if the center itself doesn't match
     */
    public static List<BlockPos> connected(BlockPos center, Direction.Axis normal, int size, Predicate<BlockPos> matches) {
        // Positions leave this set once visited, which also keeps the search inside the square.
        Set<BlockPos> unvisited = new HashSet<>(square(center, normal, size));
        List<BlockPos> found = new ArrayList<>();
        Queue<BlockPos> toVisit = new ArrayDeque<>();
        unvisited.remove(center);
        toVisit.add(center);
        while (!toVisit.isEmpty()) {
            BlockPos pos = toVisit.remove();
            if (!matches.test(pos)) {
                continue;
            }
            found.add(pos);
            for (Direction direction : Direction.values()) {
                BlockPos next = pos.relative(direction);
                if (unvisited.remove(next)) {
                    toVisit.add(next);
                }
            }
        }
        return found;
    }
}
