package com.joshuaberry.palettegadgets.client;

import java.util.ArrayList;
import java.util.List;

import com.joshuaberry.palettegadgets.network.SwapEffectPayload.Swap;
import com.mojang.blaze3d.vertex.PoseStack;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.BlockRenderDispatcher;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.RenderTypeHelper;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.client.model.data.ModelData;

/**
 * Animates changed blocks. The new block is already in the world, so this can only draw on top of it.
 *
 * <p>For an exchange or undo it draws the old block, slightly thicker, and shrinks it towards the middle of the clicked
 * side to reveal what is underneath. For a placed block it draws the same block too big and lets it settle to its
 * real size, so it seems to pop into place.
 */
public final class SwapAnimation {
    private static final float SWAP_TICKS = 7;
    private static final float PLACE_TICKS = 14;
    /** How much too big a placed block starts. */
    private static final float POP = 0.35F;

    private record Playing(Swap swap, boolean placed, long startTick) {
        float duration() {
            return placed ? PLACE_TICKS : SWAP_TICKS;
        }
    }

    private static final List<Playing> PLAYING = new ArrayList<>();
    private static long ticks;

    private SwapAnimation() {}

    public static void add(boolean placed, List<Swap> swaps) {
        for (Swap swap : swaps) {
            PLAYING.add(new Playing(swap, placed, ticks));
        }
    }

    static void tick() {
        ticks++;
        PLAYING.removeIf(playing -> ticks - playing.startTick() >= playing.duration() || Minecraft.getInstance().level == null);
    }

    static void render(RenderLevelStageEvent event) {
        ClientLevel level = Minecraft.getInstance().level;
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_BLOCK_ENTITIES || PLAYING.isEmpty() || level == null) {
            return;
        }
        PoseStack pose = event.getPoseStack();
        Vec3 camera = event.getCamera().getPosition();
        MultiBufferSource.BufferSource buffers = Minecraft.getInstance().renderBuffers().bufferSource();
        // The game runs at 20 ticks per second but draws more often, so add how far we are into the current tick.
        float now = ticks + event.getPartialTick().getGameTimeDeltaPartialTick(false);

        for (Playing playing : PLAYING) {
            float progress = Math.clamp((now - playing.startTick()) / playing.duration(), 0, 1);
            BlockPos pos = playing.swap().pos();
            pose.pushPose();
            pose.translate(pos.getX() - camera.x, pos.getY() - camera.y, pos.getZ() - camera.z);
            if (playing.placed()) {
                float left = 1 - progress;
                float size = 1.002F + POP * left * left; // starts fast and slows down as it settles
                scale(pose, size, size, size);
            } else {
                shrink(pose, playing.swap().side().getAxis(), 1 - progress * progress); // starts slowly and speeds up
            }
            drawBlock(level, pos, playing.swap().shown(), pose, buffers);
            pose.popPose();
        }
        buffers.endBatch();
    }

    /** Scales around the block's middle: smaller across the clicked side, but always a little thicker than a block. */
    private static void shrink(PoseStack pose, Direction.Axis through, float size) {
        float thickness = 1.006F;
        scale(pose,
                through == Direction.Axis.X ? thickness : size * thickness,
                through == Direction.Axis.Y ? thickness : size * thickness,
                through == Direction.Axis.Z ? thickness : size * thickness);
    }

    private static void scale(PoseStack pose, float x, float y, float z) {
        pose.translate(0.5, 0.5, 0.5); // scale around the middle instead of the corner
        pose.scale(x, y, z);
        pose.translate(-0.5, -0.5, -0.5);
    }

    /** Draws a block model with the world's lighting, the way Minecraft draws falling sand. */
    private static void drawBlock(ClientLevel level, BlockPos pos, BlockState state, PoseStack pose, MultiBufferSource buffers) {
        if (state.getRenderShape() != RenderShape.MODEL) {
            return;
        }
        BlockRenderDispatcher dispatcher = Minecraft.getInstance().getBlockRenderer();
        BakedModel model = dispatcher.getBlockModel(state);
        long seed = state.getSeed(pos);
        for (RenderType type : model.getRenderTypes(state, RandomSource.create(seed), ModelData.EMPTY)) {
            dispatcher.getModelRenderer().tesselateBlock(level, model, state, pos, pose,
                    buffers.getBuffer(RenderTypeHelper.getMovingBlockRenderType(type)), false,
                    RandomSource.create(), seed, OverlayTexture.NO_OVERLAY, ModelData.EMPTY, type);
        }
    }
}
