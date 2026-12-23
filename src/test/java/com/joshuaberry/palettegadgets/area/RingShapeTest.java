package com.joshuaberry.palettegadgets.area;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;
import java.util.stream.Collectors;

import org.junit.jupiter.api.Test;

import net.minecraft.core.BlockPos;

class RingShapeTest {
    private static final int MAX_DIAMETER = 65;
    private static final BlockPos CENTER = new BlockPos(10, 64, -10);

    private static void forEveryRing(Consumer<RingShape> test) {
        for (int diameter = 1; diameter <= MAX_DIAMETER; diameter += 2) {
            for (int thickness = 1; thickness <= RingShape.maxThickness(diameter); thickness++) {
                test.accept(new RingShape(diameter, thickness));
            }
        }
    }

    private static String draw(RingShape ring) {
        StringBuilder drawing = new StringBuilder();
        for (int z = -ring.radius(); z <= ring.radius(); z++) {
            for (int x = -ring.radius(); x <= ring.radius(); x++) {
                drawing.append(ring.contains(x, z) ? '#' : '.');
            }
            drawing.append('\n');
        }
        return drawing.toString();
    }

    @Test
    void smallRingsLookRight() {
        assertEquals("""
                .###.
                ##.##
                #...#
                ##.##
                .###.
                """, draw(new RingShape(5, 1)));
        assertEquals("""
                ..#####..
                .##...##.
                ##.....##
                #.......#
                #.......#
                #.......#
                ##.....##
                .##...##.
                ..#####..
                """, draw(new RingShape(9, 1)));
        assertEquals("""
                ..#####..
                .#######.
                ###...###
                ##.....##
                ##.....##
                ##.....##
                ###...###
                .#######.
                ..#####..
                """, draw(new RingShape(9, 2)));
    }

    /** The rule of donatj's Pixel Circle Generator in its "thick" style, written out with fractions as it does. */
    @Test
    void oneThickMatchesAPixelCircleGenerator() {
        for (int diameter = 1; diameter <= MAX_DIAMETER; diameter += 2) {
            RingShape ring = new RingShape(diameter, 1);
            double radius = diameter / 2.0;
            for (int x = -ring.radius() - 1; x <= ring.radius() + 1; x++) {
                for (int z = -ring.radius() - 1; z <= ring.radius() + 1; z++) {
                    boolean surrounded = true;
                    for (int dx = -1; dx <= 1; dx++) {
                        for (int dz = -1; dz <= 1; dz++) {
                            surrounded &= Math.sqrt((x + dx) * (x + dx) + (z + dz) * (z + dz)) <= radius;
                        }
                    }
                    boolean expected = Math.sqrt(x * x + z * z) <= radius && !surrounded;
                    assertEquals(expected, ring.contains(x, z), "Diameter " + diameter + " at " + x + ", " + z);
                }
            }
        }
    }

    @Test
    void symmetricalInAllEightDirections() {
        forEveryRing(ring -> {
            for (int x = 0; x <= ring.radius(); x++) {
                for (int z = 0; z <= x; z++) {
                    boolean expected = ring.contains(x, z);
                    int[][] mirrored = {{x, -z}, {-x, z}, {-x, -z}, {z, x}, {z, -x}, {-z, x}, {-z, -x}};
                    for (int[] pos : mirrored) {
                        assertEquals(expected, ring.contains(pos[0], pos[1]), ring + " at " + x + ", " + z);
                    }
                }
            }
        });
    }

    @Test
    void isExactlyAsWideAsItsDiameter() {
        forEveryRing(ring -> {
            assertTrue(ring.contains(ring.radius(), 0), ring.toString());
            for (int z = -ring.radius(); z <= ring.radius(); z++) {
                assertFalse(ring.contains(ring.radius() + 1, z), ring.toString());
            }
        });
    }

    @Test
    void evenDiametersAreRefused() {
        assertThrows(IllegalArgumentException.class, () -> new RingShape(4, 1));
        assertThrows(IllegalArgumentException.class, () -> new RingShape(0, 1));
        assertThrows(IllegalArgumentException.class, () -> new RingShape(-3, 1));
    }

    /** Nothing in the hole may touch the outside, not even at a corner. */
    @Test
    void holeNeverTouchesTheOutside() {
        forEveryRing(ring -> {
            RingShape disc = new RingShape(ring.diameter(), RingShape.maxThickness(ring.diameter()));
            for (int x = -ring.radius(); x <= ring.radius(); x++) {
                for (int z = -ring.radius(); z <= ring.radius(); z++) {
                    if (ring.contains(x, z) || !disc.contains(x, z)) {
                        continue; // not in the hole
                    }
                    for (int dx = -1; dx <= 1; dx++) {
                        for (int dz = -1; dz <= 1; dz++) {
                            assertTrue(disc.contains(x + dx, z + dz), ring + " leaks at " + x + ", " + z);
                        }
                    }
                }
            }
        });
    }

    /** You can walk along the whole ring without a diagonal step, so no blocks are joined only at their corners. */
    @Test
    void allBlocksTouchSideBySide() {
        forEveryRing(ring -> {
            List<BlockPos> positions = ring.positions(CENTER, 1);
            assertEquals(positions.size(), ConnectedBlocks.from(positions.getFirst(), positions).size(), ring.toString());
        });
    }

    @Test
    void fullThicknessIsASolidDisc() {
        for (int diameter = 1; diameter <= MAX_DIAMETER; diameter += 2) {
            int full = RingShape.maxThickness(diameter);
            RingShape disc = new RingShape(diameter, full);
            for (int x = -disc.radius(); x <= disc.radius(); x++) {
                for (int z = -disc.radius(); z <= disc.radius(); z++) {
                    assertEquals(Math.hypot(x, z) <= diameter / 2.0, disc.contains(x, z), disc + " at " + x + ", " + z);
                }
            }
            if (full > 1) { // one less leaves only the center open
                Set<BlockPos> open = new HashSet<>(disc.positions(CENTER, 1));
                new RingShape(diameter, full - 1).positions(CENTER, 1).forEach(open::remove);
                assertEquals(Set.of(CENTER), open, "Diameter " + diameter);
            }
        }
    }

    @Test
    void thicknessIsKeptInRange() {
        assertEquals(new RingShape(9, 5), new RingShape(9, 100));
        assertEquals(new RingShape(9, 1), new RingShape(9, 0));
        assertEquals(1, new RingShape(1, 1).positions(CENTER, 1).size());
    }

    @Test
    void eachExtraThicknessAddsToTheLast() {
        forEveryRing(ring -> {
            if (ring.thickness() > 1) {
                List<BlockPos> thinner = new RingShape(ring.diameter(), ring.thickness() - 1).positions(CENTER, 1);
                Set<BlockPos> positions = new HashSet<>(ring.positions(CENTER, 1));
                assertTrue(positions.containsAll(thinner) && positions.size() > thinner.size(), ring.toString());
            }
        });
    }

    @Test
    void heightStacksTheSameLayerUpwards() {
        List<BlockPos> positions = new RingShape(9, 1).positions(CENTER, 3);
        assertEquals(3 * 32, new HashSet<>(positions).size());
        assertEquals(3 * 32, positions.size());
        for (int y = 0; y < 3; y++) {
            int layer = CENTER.getY() + y;
            assertEquals(new HashSet<>(new RingShape(9, 1).positions(CENTER.above(y), 1)),
                    positions.stream().filter(pos -> pos.getY() == layer).collect(Collectors.toSet()));
        }
        assertEquals(CENTER.getY(), positions.getFirst().getY());
    }

    @Test
    void connectedStopsAtBreaks() {
        List<BlockPos> row = List.of(CENTER, CENTER.east(), CENTER.east(3), CENTER.east().south().below());
        assertEquals(List.of(CENTER, CENTER.east()), ConnectedBlocks.from(CENTER, row));
        assertEquals(List.of(), ConnectedBlocks.from(CENTER.west(), row));
    }
}
