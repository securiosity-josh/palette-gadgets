package com.joshuaberry.palettegadgets.area;

import net.minecraft.core.BlockPos;

/**
 * How far along a fade each position is.
 *
 * @param radial       whether it spreads out from the start in all directions, instead of running straight to the end
 * @param start        where there is nothing of the second palette yet
 * @param end          where there is only the second palette. If radial, only its distance from the start matters
 * @param widthPercent how much of the way is a fade, in the middle. The rest is solid, half at each end. 0 is a hard edge
 */
public record Gradient(boolean radial, BlockPos start, BlockPos end, int widthPercent) {
    /** From 0 at the start, and anywhere before it, to 1 at the end and beyond. */
    public double progress(BlockPos pos) {
        double lengthSquared = start.distSqr(end);
        if (lengthSquared == 0) {
            return 0;
        }
        if (radial) {
            return Math.min(1, Math.sqrt(start.distSqr(pos) / lengthSquared));
        }
        // How far the position lies in the direction of the end, ignoring how far it is off to the side.
        double along = (double) (pos.getX() - start.getX()) * (end.getX() - start.getX())
                + (double) (pos.getY() - start.getY()) * (end.getY() - start.getY())
                + (double) (pos.getZ() - start.getZ()) * (end.getZ() - start.getZ());
        return Math.clamp(along / lengthSquared, 0, 1);
    }

    /** The chance of using the second palette at a position, from 0 to 1. */
    public double chanceOfSecond(BlockPos pos) {
        double progress = progress(pos);
        if (widthPercent == 0) {
            return progress < 0.5 ? 0 : 1;
        }
        double width = widthPercent / 100.0;
        return Math.clamp((progress - (1 - width) / 2) / width, 0, 1);
    }
}
