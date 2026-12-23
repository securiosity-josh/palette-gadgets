package com.joshuaberry.builderstools.area;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.Test;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.AABB;

class BuildShapeTest {
    private static final BlockPos START = new BlockPos(0, 64, 0);

    @Test
    void everyModeStartsAtTheClickedBlockWithoutRepeats() {
        for (BuildMode mode : BuildMode.values()) {
            for (Direction side : Direction.values()) {
                for (int size = 1; size <= 16; size++) {
                    List<BlockPos> positions = shape(mode, side, size);
                    String name = mode + " " + side + " " + size;
                    assertEquals(START, positions.getFirst(), name);
                    assertEquals(positions.size(), new HashSet<>(positions).size(), name);
                    if (mode.isLine()) {
                        assertEquals(size, positions.size(), name);
                    } else if (mode == BuildMode.WALL || mode == BuildMode.FLOOR || mode == BuildMode.AREA) {
                        assertEquals(size * size, positions.size(), name);
                    }
                }
            }
        }
    }

    @Test
    void wallsStandOnTopAndHangFromTheBottom() {
        assertBox(shape(BuildMode.WALL, Direction.UP, 4), -1, 64, 0, 2, 67, 0);
        assertBox(shape(BuildMode.WALL, Direction.DOWN, 4), -1, 61, 0, 2, 64, 0);
        assertBox(shape(BuildMode.WALL, Direction.EAST, 3), 0, 63, -1, 0, 65, 1);
    }

    @Test
    void floorsReachOutFromASide() {
        assertBox(shape(BuildMode.FLOOR, Direction.EAST, 4), 0, 64, -1, 3, 64, 2);
        assertBox(shape(BuildMode.FLOOR, Direction.WEST, 4), -3, 64, -1, 0, 64, 2);
        assertBox(shape(BuildMode.FLOOR, Direction.UP, 3), -1, 64, -1, 1, 64, 1);
    }

    @Test
    void columnsAndRows() {
        assertBox(shape(BuildMode.COLUMN, Direction.UP, 5), 0, 64, 0, 0, 68, 0);
        assertBox(shape(BuildMode.COLUMN, Direction.DOWN, 5), 0, 60, 0, 0, 64, 0);
        assertBox(shape(BuildMode.COLUMN, Direction.EAST, 5), 0, 62, 0, 0, 66, 0);
        assertBox(shape(BuildMode.ROW, Direction.EAST, 5), 0, 64, 0, 4, 64, 0);
        assertBox(shape(BuildMode.ROW, Direction.UP, 5), 0, 64, -4, 0, 64, 0); // the player faces north
    }

    @Test
    void stairsComeOutTowardsThePlayersHeight() {
        assertEquals(new BlockPos(2, 66, 0), stairs(Direction.EAST, 70).getLast());
        assertEquals(new BlockPos(2, 62, 0), stairs(Direction.EAST, 60).getLast());
        assertEquals(new BlockPos(0, 66, -2), stairs(Direction.UP, 64).getLast());
        assertEquals(new BlockPos(0, 62, -2), stairs(Direction.DOWN, 64).getLast());
    }

    @Test
    void buildToMeStopsJustBeforeThePlayer() {
        assertEquals(4, toMe(Direction.EAST, box(4.2, 64, 0)));
        assertEquals(5, toMe(Direction.EAST, box(5, 64, 0)));
        assertEquals(4, toMe(Direction.WEST, box(-4.4, 64, 0))); // 0.6 wide, so its near side is at -3.8
        assertEquals(6, toMe(Direction.UP, box(0, 70, 0)));
        assertEquals(1, toMe(Direction.UP, box(3, 64, 0)), "Standing level with it");
        assertEquals(32, toMe(Direction.EAST, box(500, 64, 0)), "Limited by the range");
    }

    @Test
    void gridsSkipEveryOtherBlock() {
        Set<BlockPos> positions = new HashSet<>(shape(BuildMode.GRID, Direction.UP, 5));
        assertEquals(9, positions.size());
        assertTrue(positions.contains(START.offset(-2, 0, 2)));
        assertTrue(!positions.contains(START.east()));
    }

    private static AABB box(double x, double y, double z) {
        return new AABB(x, y, z, x + 0.6, y + 1.8, z + 0.6);
    }

    private static List<BlockPos> shape(BuildMode mode, Direction side, int size) {
        return BuildShape.positions(mode, START, side, Direction.NORTH, box(5, 64, 5), size, 32);
    }

    private static List<BlockPos> stairs(Direction side, int feet) {
        return BuildShape.positions(BuildMode.STAIRS, START, side, Direction.NORTH, box(5, feet, 0), 3, 32);
    }

    private static int toMe(Direction side, AABB player) {
        return BuildShape.positions(BuildMode.TO_ME, START, side, Direction.NORTH, player, 1, 32).size();
    }

    private static void assertBox(List<BlockPos> actual, int x1, int y1, int z1, int x2, int y2, int z2) {
        Set<BlockPos> expected = new HashSet<>();
        BlockPos.betweenClosed(x1, y1, z1, x2, y2, z2).forEach(pos -> expected.add(pos.immutable()));
        assertEquals(expected, new HashSet<>(actual));
    }
}
