package com.joshuaberry.palettegadgets.client;

import java.util.function.BiConsumer;

import org.joml.Vector3f;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;

/** Draws lines in the world. */
final class Lines {
    /** The colors of outlines, as alpha, red, green and blue. */
    static final int PLACE = 0xCC4DFF4D;
    static final int EXCHANGE = 0xCCFFBF4D;

    private Lines() {}

    /** Draws what the consumer adds, using world positions. */
    static void draw(RenderLevelStageEvent event, BiConsumer<PoseStack, VertexConsumer> drawing) {
        MultiBufferSource.BufferSource buffers = Minecraft.getInstance().renderBuffers().bufferSource();
        PoseStack pose = event.getPoseStack();
        Vec3 camera = event.getLevelRenderState().cameraRenderState.pos;
        pose.pushPose();
        // The world is drawn relative to the camera, so shift from world positions to camera positions.
        pose.translate(-camera.x, -camera.y, -camera.z);
        drawing.accept(pose, buffers.getBuffer(RenderTypes.lines()));
        pose.popPose();
        buffers.endBatch(RenderTypes.lines());
    }

    static void box(PoseStack.Pose pose, VertexConsumer lines, AABB box, int color) {
        float[] x = {(float) box.minX, (float) box.maxX};
        float[] y = {(float) box.minY, (float) box.maxY};
        float[] z = {(float) box.minZ, (float) box.maxZ};
        for (int a = 0; a < 2; a++) {
            for (int b = 0; b < 2; b++) {
                line(pose, lines, x[0], y[a], z[b], x[1], y[a], z[b], color);
                line(pose, lines, x[a], y[0], z[b], x[a], y[1], z[b], color);
                line(pose, lines, x[a], y[b], z[0], x[a], y[b], z[1], color);
            }
        }
    }

    /** Lines need their direction as the "normal", because Minecraft uses it to give them a width. */
    static void line(PoseStack.Pose pose, VertexConsumer lines, float x1, float y1, float z1, float x2, float y2, float z2, int color) {
        Vector3f direction = new Vector3f(x2 - x1, y2 - y1, z2 - z1).normalize();
        float width = Minecraft.getInstance().getWindow().getAppropriateLineWidth();
        lines.addVertex(pose, x1, y1, z1).setColor(color).setNormal(pose, direction).setLineWidth(width);
        lines.addVertex(pose, x2, y2, z2).setColor(color).setNormal(pose, direction).setLineWidth(width);
    }
}
