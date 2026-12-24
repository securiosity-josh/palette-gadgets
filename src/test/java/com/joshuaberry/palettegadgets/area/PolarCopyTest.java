package com.joshuaberry.palettegadgets.area;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.stream.IntStream;

import org.junit.jupiter.api.Test;

import net.minecraft.core.BlockPos;

class PolarCopyTest {
    private static Set<BlockPos> box(int x1, int z1, int x2, int z2, int height) {
        Set<BlockPos> blocks = new HashSet<>();
        BlockPos.betweenClosed(x1, 0, z1, x2, height - 1, z2).forEach(pos -> blocks.add(pos.immutable()));
        return blocks;
    }

    /** Solid, 1 thick in both directions, hollow, a lone block, and random ones with holes of their own. */
    private static Map<String, Set<BlockPos>> shapes() {
        Map<String, Set<BlockPos>> shapes = new LinkedHashMap<>();
        shapes.put("block", box(9, 2, 9, 2, 1));
        shapes.put("solid", box(-3, -14, 3, -8, 2));
        shapes.put("wall across", box(-5, -12, 5, -12, 2));
        shapes.put("wall outwards", box(0, -20, 0, -5, 2));
        shapes.put("over the center", box(-2, -2, 4, 3, 1));
        Set<BlockPos> room = box(6, 6, 14, 12, 2);
        room.removeAll(box(7, 7, 13, 11, 2));
        shapes.put("room", room);
        for (int seed = 0; seed < 5; seed++) {
            Random random = new Random(seed);
            Set<BlockPos> blocks = box(-6, 4, 6, 14, 2);
            blocks.removeIf(pos -> random.nextInt(100) < 35);
            shapes.put("random " + seed, blocks);
        }
        return shapes;
    }

    private static Map<BlockPos, BlockPos> place(PolarCopy copy, Set<BlockPos> blocks) {
        return copy.place(blocks, pos -> true, 0);
    }

    @Test
    void quarterTurnsAreExact() {
        BlockPos north = new BlockPos(1, 5, -10);
        List<BlockPos> expected = List.of(north, new BlockPos(10, 5, 1), new BlockPos(-1, 5, 10), new BlockPos(-10, 5, -1));
        for (int copies : List.of(4, 8, 12, 28, 60, 64)) {
            for (int quarter = 0; quarter < 4; quarter++) {
                PolarCopy copy = PolarCopy.of(quarter * copies / 4, copies, 0);
                assertTrue(copy.exact(), copies + " copies, quarter " + quarter);
                assertEquals(quarter, copy.facing());
                assertEquals(Map.of(expected.get(quarter), north), place(copy, Set.of(north)));
            }
        }
        shapes().forEach((name, blocks) -> {
            for (int quarter = 0; quarter < 4; quarter++) {
                Map<BlockPos, BlockPos> placed = place(new PolarCopy(quarter, 0), blocks);
                assertEquals(blocks.size(), placed.size(), name);
                assertEquals(blocks, new HashSet<>(placed.values()), name);
            }
        });
    }

    @Test
    void anglesAndFacings() {
        assertEquals(new PolarCopy(0, 45), PolarCopy.of(1, 8, 0));
        assertEquals(new PolarCopy(3, 45), PolarCopy.of(7, 8, 0));
        assertEquals(new PolarCopy(1, 30), PolarCopy.of(1, 3, 0));
        assertEquals(new PolarCopy(1, 0), PolarCopy.of(0, 5, 90));
        assertEquals(new PolarCopy(0, 10), PolarCopy.of(3, 4, 100)); // past a full circle
        assertEquals(0, new PolarCopy(0, 44).facing());
        assertEquals(1, new PolarCopy(0, 45).facing());
        assertEquals(0, new PolarCopy(3, 80).facing());
    }

    @Test
    void copiesAreSymmetrical() {
        shapes().forEach((name, blocks) -> {
            for (int copies : List.of(4, 8, 12, 20, 64)) {
                Set<BlockPos> all = new HashSet<>();
                for (int i = 0; i < copies; i++) {
                    all.addAll(place(PolarCopy.of(i, copies, 0), blocks).keySet());
                }
                assertEquals(all, place(new PolarCopy(1, 0), all).keySet(), name + ", " + copies + " copies");
            }
        });
    }

    @Test
    void neverLeavesGaps() {
        shapes().forEach((name, blocks) -> {
            for (double angle = 0.5; angle < 90; angle += 0.5) {
                String what = name + " at " + angle;
                double cos = Math.cos(Math.toRadians(angle));
                double sin = Math.sin(Math.toRadians(angle));
                Map<BlockPos, BlockPos> placed = place(new PolarCopy(0, angle), blocks);
                Set<BlockPos> filled = placed.keySet();
                assertTrue(blocks.containsAll(placed.values()), what);

                // Every position whose middle is inside the turned shape has a block.
                for (int x = -25; x <= 25; x++) {
                    for (int z = -25; z <= 25; z++) {
                        BlockPos from = new BlockPos((int) Math.round(x * cos + z * sin), 0, (int) Math.round(z * cos - x * sin));
                        assertTrue(!blocks.contains(from) || filled.contains(new BlockPos(x, 0, z)), what + ": hole at " + x + ", " + z);
                    }
                }
                // Blocks that touched are still joined, by their sides.
                for (BlockPos pos : blocks) {
                    for (BlockPos next : List.of(pos.east(), pos.south(), pos.above())) {
                        if (blocks.contains(next)) {
                            assertTrue(joined(filled, turn(pos, cos, sin), turn(next, cos, sin)), what + ": " + pos + " and " + next + " came apart");
                        }
                    }
                }
                // And it isn't spread out either.
                for (Map.Entry<BlockPos, BlockPos> entry : placed.entrySet()) {
                    BlockPos middle = turn(entry.getValue(), cos, sin);
                    assertTrue(entry.getKey().distManhattan(middle) <= 1, what + ": " + entry);
                }
            }
        });
    }

    private static BlockPos turn(BlockPos pos, double cos, double sin) {
        return new BlockPos((int) Math.round(pos.getX() * cos - pos.getZ() * sin), pos.getY(), (int) Math.round(pos.getX() * sin + pos.getZ() * cos));
    }

    private static boolean joined(Set<BlockPos> filled, BlockPos a, BlockPos b) {
        return filled.contains(a) && filled.contains(b) && (a.distManhattan(b) <= 1
                || a.distManhattan(b) == 2 && (filled.contains(new BlockPos(a.getX(), a.getY(), b.getZ())) || filled.contains(new BlockPos(b.getX(), a.getY(), a.getZ()))));
    }

    @Test
    void onlySolidBlocksFillGaps() {
        Set<BlockPos> blocks = box(-5, -12, 5, -12, 1);
        for (double angle = 1; angle < 90; angle++) {
            Map<BlockPos, BlockPos> placed = new PolarCopy(0, angle).place(blocks, pos -> false, 0);
            assertEquals(placed.size(), new HashSet<>(placed.values()).size(), "Copied one twice at " + angle);
            // A solid block wins from others that round to the same place.
            Map<BlockPos, BlockPos> one = new PolarCopy(0, angle).place(blocks, pos -> pos.getX() == 2, 0);
            assertTrue(one.containsValue(new BlockPos(2, 0, -12)), "Lost the solid block at " + angle);
        }
    }

    @Test
    void radiusSnapPutsCopiesAgainstTheWall() {
        for (int radius : IntStream.rangeClosed(3, 32).toArray()) {
            RingShape wall = new RingShape(2 * radius + 1, 1);
            Set<BlockPos> ring = new HashSet<>(wall.positions(BlockPos.ZERO, 1));
            for (int away : List.of(1, 4)) { // already against it, and too far out
                Set<BlockPos> buttress = box(-1, -radius - away - 2, 1, -radius - away, 1);
                for (int copies : List.of(8, 12, 7)) {
                    for (int i = 0; i < copies; i++) {
                        Set<BlockPos> placed = PolarCopy.of(i, copies, 0).place(buttress, pos -> true, radius).keySet();
                        String what = "radius " + radius + ", " + away + " away, copy " + i + " of " + copies;
                        assertTrue(placed.stream().noneMatch(ring::contains), what + " is in the wall");
                        assertTrue(placed.stream().anyMatch(pos -> touches(ring, pos)), what + " doesn't touch the wall");
                        assertTrue(placed.stream().allMatch(pos -> pos.getX() * pos.getX() + pos.getZ() * pos.getZ() > radius * radius), what + " is inside");
                    }
                }
            }
        }
        // From the inside.
        Set<BlockPos> ring = new HashSet<>(new RingShape(21, 1).positions(BlockPos.ZERO, 1));
        for (int i = 0; i < 8; i++) {
            Set<BlockPos> placed = PolarCopy.of(i, 8, 0).place(box(0, -7, 0, -6, 1), pos -> true, 10).keySet();
            assertTrue(placed.stream().noneMatch(ring::contains) && placed.stream().anyMatch(pos -> touches(ring, pos)), "copy " + i + ": " + placed);
            assertTrue(placed.stream().allMatch(pos -> pos.getX() * pos.getX() + pos.getZ() * pos.getZ() < 100), "copy " + i + " is outside");
        }
    }

    private static boolean touches(Set<BlockPos> ring, BlockPos pos) {
        return new ArrayList<>(List.of(pos.north(), pos.east(), pos.south(), pos.west())).stream().anyMatch(ring::contains);
    }
}
