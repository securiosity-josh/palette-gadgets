package com.joshuaberry.palettegadgets.area;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashSet;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;

class FlatAreaTest {
    private static final BlockPos CENTER = new BlockPos(10, 64, -10);

    @ParameterizedTest
    @EnumSource(Direction.Axis.class)
    void squareIsFlatAndHasNoDuplicates(Direction.Axis normal) {
        List<BlockPos> positions = FlatArea.square(CENTER, normal, 5);

        assertEquals(25, new HashSet<>(positions).size());
        assertEquals(25, positions.size());
        for (BlockPos pos : positions) {
            assertEquals(CENTER.get(normal), pos.get(normal));
            for (Direction.Axis axis : Direction.Axis.values()) {
                assertTrue(Math.abs(pos.get(axis) - CENTER.get(axis)) <= 2);
            }
        }
    }

    @Test
    void centerComesFirstAndCornersLast() {
        List<BlockPos> positions = FlatArea.square(CENTER, Direction.Axis.Y, 3);
        assertEquals(CENTER, positions.getFirst());
        assertEquals(2, positions.getLast().distSqr(CENTER));
    }

    @Test
    void sizeOneIsJustTheCenter() {
        assertEquals(List.of(CENTER), FlatArea.square(CENTER, Direction.Axis.X, 1));
    }

    /** Reads a 5x5 floor plan, where '#' matches. The middle character is the center. */
    private static List<BlockPos> connectedIn(String... rows) {
        return FlatArea.connected(CENTER, Direction.Axis.Y, 5, pos ->
                rows[pos.getZ() - CENTER.getZ() + 2].charAt(pos.getX() - CENTER.getX() + 2) == '#');
    }

    @Test
    void connectedDoesNotJumpGaps() {
        assertEquals(15, connectedIn(
                "###.#",
                "###.#",
                "###.#",
                "###.#",
                "###.#").size());
    }

    @Test
    void connectedGoesAroundCorners() {
        assertEquals(13, connectedIn(
                "#####",
                "#....",
                "#.#..",
                "#.#..",
                "###..").size());
    }

    @Test
    void connectedIgnoresDiagonalsAndNeedsAMatchingCenter() {
        assertEquals(List.of(CENTER), connectedIn("#...#", ".#.#.", "..#..", ".#.#.", "#...#"));
        assertEquals(List.of(), connectedIn("#####", "#####", "##.##", "#####", "#####"));
    }

    @Test
    void connectedStaysInsideTheSquare() {
        assertEquals(new HashSet<>(FlatArea.square(CENTER, Direction.Axis.Z, 5)),
                new HashSet<>(FlatArea.connected(CENTER, Direction.Axis.Z, 5, pos -> true)));
    }

    @Test
    void evenSizesReachOneFurtherInThePositiveDirection() {
        assertEquals(new HashSet<>(List.of(CENTER, CENTER.east(), CENTER.south(), CENTER.east().south())),
                new HashSet<>(FlatArea.square(CENTER, Direction.Axis.Y, 2)));
        assertEquals(256, new HashSet<>(FlatArea.square(CENTER, Direction.Axis.X, 16)).size());
    }

    @Test
    void rejectsSizesBelowOne() {
        assertThrows(IllegalArgumentException.class, () -> FlatArea.square(CENTER, Direction.Axis.Y, 0));
    }
}
