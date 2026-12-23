package com.joshuaberry.palettegadgets.area;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

import net.minecraft.core.BlockPos;

/**
 * A flat ring or disc around a center block.
 *
 * <p>A block belongs to the circle if its middle is no further than half the diameter from the center, which is the rule
 * most pixel circle generators use. The outline of a ring that is 1 thick is every block of the circle that touches the
 * outside, even if only at a corner. Generators call this the "thick" style. Their "thin" style leaves out blocks that touch
 * only at a corner, but then the ring itself has gaps where its blocks only meet at the corners.
 *
 * @param diameter  how wide the circle is. Always odd, so there is a single center block
 * @param thickness how many blocks from the outside inwards. At {@link #maxThickness} it is a solid disc
 */
public record RingShape(int diameter, int thickness) {
    public RingShape {
        if (diameter < 1 || diameter % 2 == 0) {
            throw new IllegalArgumentException("Diameter must be odd and positive, got " + diameter);
        }
        thickness = Math.clamp(thickness, 1, maxThickness(diameter));
    }

    /** The radius counted in blocks, including the center block. */
    public static int maxThickness(int diameter) {
        return (diameter + 1) / 2;
    }

    public int radius() {
        return diameter / 2;
    }

    /** Whether the block this far from the center is part of the ring. */
    public boolean contains(int x, int z) {
        return inCircle(x, z, diameter) && !inHole(x, z);
    }

    private boolean inHole(int x, int z) {
        if (thickness == 1) {
            // Not part of the outline if all 8 neighbours are in the circle. The one furthest out decides.
            return inCircle(Math.abs(x) + 1, Math.abs(z) + 1, diameter);
        }
        // From 2 thick, simply taking away a smaller circle never leaves gaps.
        return inCircle(x, z, diameter - 2 * thickness);
    }

    /** Compares squares of whole numbers, doubled to avoid the half in the radius, so there are no rounding errors. */
    private static boolean inCircle(int x, int z, int diameter) {
        return diameter > 0 && 4 * (x * x + z * z) <= diameter * diameter;
    }

    /** All positions of a ring wall, from the bottom up. Each layer goes around like the hand of a clock. */
    public List<BlockPos> positions(BlockPos center, int height) {
        List<BlockPos> layer = new ArrayList<>();
        for (int x = -radius(); x <= radius(); x++) {
            for (int z = -radius(); z <= radius(); z++) {
                if (contains(x, z)) {
                    layer.add(new BlockPos(x, 0, z));
                }
            }
        }
        layer.sort(Comparator.comparingDouble((BlockPos pos) -> Math.atan2(pos.getZ(), pos.getX()))
                .thenComparingInt(pos -> pos.getX() * pos.getX() + pos.getZ() * pos.getZ()));

        List<BlockPos> positions = new ArrayList<>(layer.size() * height);
        for (int y = 0; y < height; y++) {
            for (BlockPos pos : layer) {
                positions.add(center.offset(pos.getX(), y, pos.getZ()));
            }
        }
        return positions;
    }
}
