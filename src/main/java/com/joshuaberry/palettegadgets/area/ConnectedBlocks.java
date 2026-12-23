package com.joshuaberry.palettegadgets.area;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Queue;
import java.util.Set;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;

/** Finds which of a set of positions can be reached from a start by going through touching sides. */
public final class ConnectedBlocks {
    private ConnectedBlocks() {}

    /** Nearest first. Empty if the start is not one of the positions. */
    public static List<BlockPos> from(BlockPos start, Collection<BlockPos> positions) {
        Set<BlockPos> unvisited = new HashSet<>(positions);
        List<BlockPos> found = new ArrayList<>();
        Queue<BlockPos> queue = new ArrayDeque<>();
        if (unvisited.remove(start)) {
            queue.add(start.immutable());
        }
        while (!queue.isEmpty()) {
            BlockPos pos = queue.remove();
            found.add(pos);
            for (Direction direction : Direction.values()) {
                BlockPos next = pos.relative(direction);
                if (unvisited.remove(next)) {
                    queue.add(next);
                }
            }
        }
        return found;
    }
}
