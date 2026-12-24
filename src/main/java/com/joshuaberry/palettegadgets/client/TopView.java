package com.joshuaberry.palettegadgets.client;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.BlockPos;

/** A small drawing of a polar array from above, scaled to fit. Worked out once, because there can be tens of thousands of blocks. */
class TopView {
    private static final byte COPY = 1;
    private static final byte ORIGINAL = 2;
    private static final byte CENTER = 3;

    /** A row of squares next to each other in the same color. Drawing those at once saves a lot of work. */
    private record Strip(int x, int z, int length, byte kind) {}

    private final List<Strip> strips = new ArrayList<>();
    /** Pixels for each square. */
    private final int cell;

    /**
     * @param original relative to the center
     * @param copies   positions in the world
     * @param radius   how many pixels fit between the center and the edge
     */
    TopView(Collection<BlockPos> original, Collection<BlockPos> copies, BlockPos center, int radius) {
        double furthest = 1;
        for (BlockPos pos : original) {
            furthest = Math.max(furthest, Math.hypot(pos.getX(), pos.getZ()));
        }
        for (BlockPos pos : copies) {
            furthest = Math.max(furthest, Math.hypot(pos.getX() - center.getX(), pos.getZ() - center.getZ()));
        }
        cell = Math.clamp((int) (radius / (furthest + 0.5)), 1, 8);
        // If even one pixel for each block is too much, several blocks share one.
        double scale = Math.min(1, radius / (furthest + 0.5));
        int size = (int) Math.ceil(furthest * scale) + 1;
        byte[][] squares = new byte[2 * size + 1][2 * size + 1];
        copies.forEach(pos -> mark(squares, size, scale, pos.getX() - center.getX(), pos.getZ() - center.getZ(), COPY));
        original.forEach(pos -> mark(squares, size, scale, pos.getX(), pos.getZ(), ORIGINAL));
        mark(squares, size, scale, 0, 0, CENTER);
        for (int z = 0; z < squares.length; z++) {
            for (int x = 0; x < squares.length; x++) {
                int start = x;
                while (x + 1 < squares.length && squares[z][x + 1] == squares[z][start]) {
                    x++;
                }
                if (squares[z][start] != 0) {
                    strips.add(new Strip(start - size, z - size, x - start + 1, squares[z][start]));
                }
            }
        }
    }

    private static void mark(byte[][] squares, int size, double scale, int x, int z, byte kind) {
        squares[size + (int) Math.round(z * scale)][size + (int) Math.round(x * scale)] = kind;
    }

    void draw(GuiGraphics graphics, int centerX, int centerY, int copyColor) {
        int left = centerX - cell / 2;
        int top = centerY - cell / 2;
        for (Strip strip : strips) {
            graphics.fill(left + strip.x * cell, top + strip.z * cell, left + (strip.x + strip.length) * cell, top + (strip.z + 1) * cell,
                    strip.kind == CENTER ? 0xFFFFD060 : strip.kind == ORIGINAL ? 0xFFFFFFFF : copyColor);
        }
    }
}
