package com.joshuaberry.palettegadgets.client;

import org.joml.Matrix4f;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.GameRenderer;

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

    static void drawSlice(GuiGraphics graphics, int centerX, int centerY, double from, double to, double inner, double outer, int color) {
        graphics.flush(); // GuiGraphics draws some things late; make sure they end up below this
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableCull();
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        Matrix4f pose = graphics.pose().last().pose();
        // A strip of triangles, zigzagging between the outer and inner edge.
        BufferBuilder buffer = Tesselator.getInstance().begin(VertexFormat.Mode.TRIANGLE_STRIP, DefaultVertexFormat.POSITION_COLOR);
        int steps = Math.max(1, (int) Math.ceil((to - from) * 90));
        for (int i = 0; i <= steps; i++) {
            double turn = from + (to - from) * i / steps;
            buffer.addVertex(pose, (float) (centerX + x(turn, outer)), (float) (centerY + y(turn, outer)), 0).setColor(color);
            buffer.addVertex(pose, (float) (centerX + x(turn, inner)), (float) (centerY + y(turn, inner)), 0).setColor(color);
        }
        BufferUploader.drawWithShader(buffer.buildOrThrow());
        RenderSystem.enableCull();
        RenderSystem.disableBlend();
    }
}
