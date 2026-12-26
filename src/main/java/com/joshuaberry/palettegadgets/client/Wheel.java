package com.joshuaberry.palettegadgets.client;

import org.joml.Matrix3x2f;
import org.joml.Matrix3x2fc;

import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.vertex.VertexConsumer;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.gui.render.TextureSetup;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.state.gui.GuiElementRenderState;

/** Draws the slices of the wheel in the settings menu. Angles are parts of a full turn, clockwise from the top. */
final class Wheel {
    static final int OUTER = 58;
    static final int INNER = 25;
    /** Where to put something in the middle of a slice. */
    static final int MIDDLE = 42;

    private Wheel() {}

    static double x(double turn, double radius) {
        return Math.sin(turn * 2 * Math.PI) * radius;
    }

    static double y(double turn, double radius) {
        return -Math.cos(turn * 2 * Math.PI) * radius;
    }

    /** The angle of a point relative to the wheel's center, from 0 to 1. */
    static double turnAt(double x, double y) {
        double turn = Math.atan2(x, -y) / (2 * Math.PI);
        return turn < 0 ? turn + 1 : turn;
    }

    static void drawSlice(GuiGraphicsExtractor graphics, int centerX, int centerY, double from, double to, double inner, double outer, int color) {
        // Remember the current pose, as menus only collect what to draw here, and draw it later.
        graphics.submitGuiElementRenderState(new Slice(new Matrix3x2f(graphics.pose()), centerX, centerY, from, to, inner, outer, color));
    }

    private record Slice(Matrix3x2fc pose, int centerX, int centerY, double from, double to, double inner, double outer, int color)
            implements GuiElementRenderState {
        /** Narrow four-sided pieces, each between two points on the outer and two on the inner edge. */
        @Override
        public void buildVertices(VertexConsumer vertices) {
            int steps = Math.max(1, (int) Math.ceil((to - from) * 90));
            for (int i = 0; i < steps; i++) {
                double start = from + (to - from) * i / steps;
                double end = from + (to - from) * (i + 1) / steps;
                // Always counterclockwise, because Minecraft only draws the front of shapes.
                vertex(vertices, start, outer);
                vertex(vertices, start, inner);
                vertex(vertices, end, inner);
                vertex(vertices, end, outer);
            }
        }

        private void vertex(VertexConsumer vertices, double turn, double radius) {
            vertices.addVertexWith2DPose(pose, (float) (centerX + x(turn, radius)), (float) (centerY + y(turn, radius))).setColor(color);
        }

        @Override
        public RenderPipeline pipeline() {
            return RenderPipelines.GUI;
        }

        @Override
        public TextureSetup textureSetup() {
            return TextureSetup.noTexture();
        }

        @Override
        public ScreenRectangle scissorArea() {
            return null; // nothing is cut off
        }

        /** Minecraft uses this to find out what overlaps, and so has to be drawn in order. */
        @Override
        public ScreenRectangle bounds() {
            int radius = (int) Math.ceil(outer);
            return new ScreenRectangle(centerX - radius, centerY - radius, 2 * radius, 2 * radius).transformMaxBounds(pose);
        }
    }
}
