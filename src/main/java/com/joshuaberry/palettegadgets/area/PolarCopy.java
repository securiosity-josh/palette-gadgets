package com.joshuaberry.palettegadgets.area;

import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;

import net.minecraft.core.BlockPos;

/**
 * How far one copy of a polar array is turned, clockwise seen from above, and where that puts its blocks. All positions are
 * relative to the center.
 *
 * <p>The turn is split into quarter turns, which fit the grid exactly, and what is left. Only the rest needs rounding, and it is
 * always done before the quarter turns. That way copies a quarter turn apart are exactly the same, whatever the rounding does.
 *
 * @param quarters 0 to 3 quarter turns
 * @param rest     the other degrees, from 0 up to but not including 90
 */
public record PolarCopy(int quarters, double rest) {
    /** How far a copy may be pushed to reach the wall. */
    private static final int MAX_PUSH = 128;
    private static final List<BlockPos> SIDEWAYS = List.of(BlockPos.ZERO.north(), BlockPos.ZERO.east(), BlockPos.ZERO.south(), BlockPos.ZERO.west());

    /** Divides whole numbers, so that for example copy 7 of 28 is exactly a quarter turn. */
    public static PolarCopy of(int index, int copies, int startAngle) {
        long turn = 360L * index + (long) startAngle * copies; // in 1/copies of a degree
        long quarter = 90L * copies;
        return new PolarCopy((int) Math.floorMod(turn / quarter, 4L), (double) (turn % quarter) / copies);
    }

    /** Whether every block lands exactly on the grid. */
    public boolean exact() {
        return rest == 0;
    }

    /** The nearest number of quarter turns, for blocks that can only face 4 ways. */
    public int facing() {
        return (quarters + (rest >= 45 ? 1 : 0)) % 4;
    }

    /**
     * Turns the blocks. For copies that aren't exact, blocks are rounded to the grid and gaps are filled with the block next to
     * them: any position inside the turned shape gets a block, and solid blocks that touched still do, with their sides and not
     * only their corners. Like the rings, so a wall stays closed.
     *
     * @param blocks     the blocks to copy
     * @param solid      whether a block may be used to fill gaps. An extra torch or door would be odd
     * @param wallRadius the radius of the wall to push the copy against, or 0 to leave it where it is
     * @return for each position of the copy, which of the blocks goes there
     */
    public Map<BlockPos, BlockPos> place(Collection<BlockPos> blocks, Predicate<BlockPos> solid, int wallRadius) {
        Map<BlockPos, BlockPos> turned = exact() ? unchanged(blocks) : new Rounding(blocks, solid).run();
        BlockPos push = wallRadius == 0 ? BlockPos.ZERO : push(blocks, turned.keySet(), wallRadius);
        Map<BlockPos, BlockPos> placed = new LinkedHashMap<>();
        turned.forEach((to, from) -> placed.put(quarterTurns(to.offset(push)), from));
        return placed;
    }

    private static Map<BlockPos, BlockPos> unchanged(Collection<BlockPos> blocks) {
        Map<BlockPos, BlockPos> same = new LinkedHashMap<>();
        blocks.forEach(pos -> same.put(pos, pos));
        return same;
    }

    private BlockPos quarterTurns(BlockPos pos) {
        return switch (quarters) {
            case 1 -> new BlockPos(-pos.getZ(), pos.getY(), pos.getX());
            case 2 -> new BlockPos(-pos.getX(), pos.getY(), -pos.getZ());
            case 3 -> new BlockPos(pos.getZ(), pos.getY(), -pos.getX());
            default -> pos;
        };
    }

    /** Does the part of the turn that isn't a quarter turn. */
    private final class Rounding {
        private final double cos = Math.cos(Math.toRadians(rest));
        private final double sin = Math.sin(Math.toRadians(rest));
        private final Collection<BlockPos> blocks;
        private final Predicate<BlockPos> solid;
        private final Set<BlockPos> solids = new HashSet<>();
        private final Map<BlockPos, BlockPos> result = new LinkedHashMap<>();

        Rounding(Collection<BlockPos> blocks, Predicate<BlockPos> solid) {
            this.blocks = blocks;
            this.solid = solid;
        }

        Map<BlockPos, BlockPos> run() {
            // Solid ones first, so a torch never takes the place of a piece of wall.
            blocks.stream().filter(solid).forEach(pos -> {
                solids.add(pos);
                result.merge(turn(pos), pos, this::closest);
            });
            Map<BlockPos, BlockPos> others = new HashMap<>();
            for (BlockPos pos : blocks) {
                BlockPos to = turn(pos);
                if (!solids.contains(pos) && !result.containsKey(to)) {
                    others.merge(to, pos, this::closest);
                }
            }
            for (BlockPos pos : blocks) {
                if (solids.contains(pos)) {
                    fillAround(pos);
                }
            }
            for (BlockPos pos : blocks) {
                if (solids.contains(pos)) {
                    join(pos, pos.east());
                    join(pos, pos.south());
                }
            }
            for (BlockPos pos : blocks) {
                BlockPos to = turn(pos);
                if (pos.equals(others.get(to))) {
                    result.putIfAbsent(to, pos); // unless a gap was filled there
                }
            }
            return result;
        }

        private BlockPos turn(BlockPos pos) {
            return new BlockPos((int) Math.round(pos.getX() * cos - pos.getZ() * sin), pos.getY(),
                    (int) Math.round(pos.getX() * sin + pos.getZ() * cos));
        }

        /** How far a position is from a block, after turning it back. */
        private double distance(BlockPos turned, BlockPos block) {
            double dx = turned.getX() * cos + turned.getZ() * sin - block.getX();
            double dz = turned.getZ() * cos - turned.getX() * sin - block.getZ();
            return dx * dx + dz * dz;
        }

        /** When two blocks round to the same position, the one that belongs there most. */
        private BlockPos closest(BlockPos first, BlockPos second) {
            BlockPos to = turn(first);
            return distance(to, second) < distance(to, first) - 1e-9 ? second : first;
        }

        /** Going the other way, from the positions back to the blocks, shows which ones were missed. They are always next to a hit one. */
        private void fillAround(BlockPos block) {
            BlockPos middle = turn(block);
            for (int x = -1; x <= 1; x++) {
                for (int z = -1; z <= 1; z++) {
                    BlockPos to = middle.offset(x, 0, z);
                    BlockPos from = new BlockPos((int) Math.round(to.getX() * cos + to.getZ() * sin), to.getY(),
                            (int) Math.round(to.getZ() * cos - to.getX() * sin));
                    if (from.equals(block)) {
                        result.putIfAbsent(to, block);
                    }
                }
            }
        }

        /** If two blocks that touched now only meet at a corner, adds one block to join them. */
        private void join(BlockPos first, BlockPos second) {
            if (!solids.contains(second)) {
                return;
            }
            BlockPos a = turn(first);
            BlockPos b = turn(second);
            BlockPos one = new BlockPos(a.getX(), a.getY(), b.getZ());
            BlockPos other = new BlockPos(b.getX(), a.getY(), a.getZ());
            if (a.getX() == b.getX() || a.getZ() == b.getZ() || result.containsKey(one) || result.containsKey(other)) {
                return;
            }
            // The one that sticks out least.
            BlockPos joint = distance(one, first) + distance(one, second) <= distance(other, first) + distance(other, second) + 1e-9 ? one : other;
            result.put(joint, distance(joint, second) < distance(joint, first) - 1e-9 ? second : first);
        }
    }

    /**
     * The smallest push, straight in or out, that puts the copy against a wall made with the Ring Gadget at this radius. Copies of
     * something outside the wall end up against its outside, others against its inside.
     */
    private BlockPos push(Collection<BlockPos> blocks, Set<BlockPos> turned, int wallRadius) {
        double x = blocks.stream().mapToInt(BlockPos::getX).average().orElse(0);
        double z = blocks.stream().mapToInt(BlockPos::getZ).average().orElse(0);
        double distance = Math.sqrt(x * x + z * z);
        if (distance < 0.5) {
            return BlockPos.ZERO; // around the center itself, so there is no in or out
        }
        double cos = Math.cos(Math.toRadians(rest));
        double sin = Math.sin(Math.toRadians(rest));
        double outX = (x * cos - z * sin) / distance;
        double outZ = (x * sin + z * cos) / distance;
        int diameter = 2 * wallRadius + 1;
        RingShape wall = new RingShape(diameter, 1);
        RingShape disc = new RingShape(diameter, RingShape.maxThickness(diameter));
        boolean outside = distance > wallRadius;
        // A diagonal push moves both ways at once, so it can jump from only meeting the wall at a corner to being inside it. If no
        // straight push fits, try again with one block to the side.
        for (List<BlockPos> nudges : List.of(List.of(BlockPos.ZERO), SIDEWAYS)) {
            for (int i = 0; i <= 2 * MAX_PUSH; i++) {
                int push = i % 2 == 0 ? i / 2 : -(i + 1) / 2; // 0, -1, 1, -2, 2, ...
                for (BlockPos nudge : nudges) {
                    BlockPos offset = nudge.offset((int) Math.round(push * outX), 0, (int) Math.round(push * outZ));
                    if (isAgainst(turned, offset, wall, disc, outside)) {
                        return offset;
                    }
                }
            }
        }
        return BlockPos.ZERO; // too big to fit inside
    }

    private static boolean isAgainst(Set<BlockPos> blocks, BlockPos offset, RingShape wall, RingShape disc, boolean outside) {
        boolean touches = false;
        for (BlockPos pos : blocks) {
            int x = pos.getX() + offset.getX();
            int z = pos.getZ() + offset.getZ();
            boolean free = outside ? !disc.contains(x, z) : disc.contains(x, z) && !wall.contains(x, z);
            if (!free) {
                return false;
            }
            touches |= wall.contains(x + 1, z) || wall.contains(x - 1, z) || wall.contains(x, z + 1) || wall.contains(x, z - 1);
        }
        return touches;
    }
}
