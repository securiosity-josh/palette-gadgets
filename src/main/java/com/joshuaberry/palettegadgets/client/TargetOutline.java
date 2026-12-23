package com.joshuaberry.palettegadgets.client;

import java.util.List;

import com.joshuaberry.palettegadgets.item.GadgetAction;
import com.joshuaberry.palettegadgets.item.PaletteGadgetItem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;

/** Outlines the blocks a held tool would change. Without it you couldn't tell what you are aiming at from far away. */
final class TargetOutline {
    private static List<BlockPos> targets = List.of();
    private static boolean exchanging;

    private TargetOutline() {}

    /** Works out the targets once per tick rather than per frame, as big areas take some work. */
    static void tick(LocalPlayer player) {
        targets = List.of();
        if (player == null || player.isSpectator()) {
            return;
        }
        for (InteractionHand hand : InteractionHand.values()) {
            ItemStack stack = player.getItemInHand(hand);
            if (stack.getItem() instanceof PaletteGadgetItem tool) {
                targets = tool.previewTargets(player, hand, stack);
                exchanging = tool.action(stack) == GadgetAction.EXCHANGE;
                return;
            }
        }
    }

    static List<BlockPos> targets() {
        return targets;
    }

    static void render(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES || targets.isEmpty()) {
            return;
        }
        PoseStack pose = event.getPoseStack();
        Vec3 camera = event.getCamera().getPosition();
        MultiBufferSource.BufferSource buffers = Minecraft.getInstance().renderBuffers().bufferSource();
        VertexConsumer lines = buffers.getBuffer(RenderType.lines());

        pose.pushPose();
        // The world is drawn relative to the camera, so shift from world positions to camera positions.
        pose.translate(-camera.x, -camera.y, -camera.z);
        for (BlockPos pos : targets) {
            // Slightly larger than the block, so the lines don't flicker against its faces.
            AABB box = new AABB(pos).inflate(0.003);
            LevelRenderer.renderLineBox(pose, lines, box, exchanging ? 1.0F : 0.3F, exchanging ? 0.75F : 1.0F, 0.3F, 0.8F);
        }
        pose.popPose();
        buffers.endBatch(RenderType.lines());
    }
}
