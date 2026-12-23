package com.joshuaberry.palettegadgets.client;

import java.util.Map;

import org.joml.Matrix4f;

import com.joshuaberry.palettegadgets.item.AnchoredGadgetItem;
import com.joshuaberry.palettegadgets.item.PaletteGadgetItem;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexBuffer;
import com.mojang.blaze3d.vertex.VertexFormat;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.client.renderer.block.BlockRenderDispatcher;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.client.model.data.ModelData;

/**
 * Shows the blocks a held gadget is about to place, see-through.
 *
 * <p>There can be thousands, so they are turned into one mesh that stays on the graphics card, and is only made again when
 * the blocks change. That is also how Minecraft draws the world itself.
 */
final class GhostBlocks {
    /** How long the preview stays away after an exchange, so the player can see the result instead of the next mix. */
    private static final int QUIET_TICKS = 40;
    /** Slightly bigger than the real thing, so it doesn't flicker against a block that is being replaced. */
    private static final float SIZE = 1.004F;

    private static Map<BlockPos, BlockState> shown = Map.of();
    private static ClientLevel shownIn;
    private static AnchoredGadgetItem.Forecast shownForecast;
    private static int quietTicks;
    private static BlockPos quietAt = BlockPos.ZERO;

    private static VertexBuffer mesh;
    /** The mesh is relative to this block, because numbers on the graphics card get imprecise far from the world's center. */
    private static BlockPos origin = BlockPos.ZERO;
    private static boolean outdated;

    private GhostBlocks() {}

    /** Must come after the outlines' ticks, because it uses what they found. */
    static void tick(LocalPlayer player) {
        quietTicks = Math.max(0, quietTicks - 1);
        Map<BlockPos, BlockState> wanted = player == null || player.isSpectator() || !ClientConfig.preview() ? Map.of() : find(player);
        ClientLevel level = Minecraft.getInstance().level;
        if (wanted != shown && !wanted.equals(shown) || level != shownIn) {
            shown = wanted;
            shownIn = level;
            outdated = true;
        }
        if (wanted.isEmpty()) {
            shownForecast = null;
        }
    }

    private static Map<BlockPos, BlockState> find(LocalPlayer player) {
        for (InteractionHand hand : InteractionHand.values()) {
            ItemStack stack = player.getItemInHand(hand);
            if (!(stack.getItem() instanceof PaletteGadgetItem gadget)) {
                continue; // like the outlines and the menu, this uses the first gadget only
            }
            boolean anchored = gadget instanceof AnchoredGadgetItem;
            BlockPos aimed = PaletteGadgetItem.aim(player, stack).getBlockPos();
            if (player.getCooldowns().isOnCooldown(gadget)) { // every exchange ends with one
                quietTicks = QUIET_TICKS;
                quietAt = aimed;
            }
            // Looking at another block ends it early, but a ring or gradient stays where it is wherever you look.
            if (player.isSecondaryUseActive() || quietTicks > 0 && (anchored || aimed.equals(quietAt))) {
                return Map.of();
            }
            if (!anchored) {
                return gadget.previewBlocks(player, hand, stack, TargetOutline.targets());
            }
            // These can be huge, so follow the forecast, which is made less often for bigger shapes.
            AnchoredGadgetItem.Forecast forecast = ShapePreview.forecast();
            if (forecast == null) {
                return Map.of();
            }
            if (forecast == shownForecast) {
                return shown;
            }
            shownForecast = forecast;
            return gadget.previewBlocks(player, hand, stack, forecast.plan());
        }
        return Map.of();
    }

    static void render(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES) {
            return;
        }
        if (outdated) {
            outdated = false;
            rebuild();
        }
        if (mesh != null) {
            draw(event);
        }
    }

    private static void rebuild() {
        if (mesh != null) {
            mesh.close(); // the graphics card's memory isn't cleaned up by Java
            mesh = null;
        }
        if (shown.isEmpty() || shownIn == null) {
            return;
        }
        origin = shown.keySet().iterator().next();
        try (ByteBufferBuilder memory = new ByteBufferBuilder(RenderType.SMALL_BUFFER_SIZE)) {
            BufferBuilder builder = new BufferBuilder(memory, VertexFormat.Mode.QUADS, DefaultVertexFormat.BLOCK);
            GhostView view = new GhostView(shownIn, shown);
            PoseStack pose = new PoseStack();
            shown.forEach((pos, state) -> addBlock(view, pos, state, pose, builder));
            MeshData data = builder.build();
            if (data != null) { // null if none of the blocks have a model
                mesh = new VertexBuffer(VertexBuffer.Usage.DYNAMIC);
                mesh.bind();
                mesh.upload(data);
                VertexBuffer.unbind();
            }
        }
    }

    private static void addBlock(GhostView view, BlockPos pos, BlockState state, PoseStack pose, BufferBuilder builder) {
        if (state.getRenderShape() != RenderShape.MODEL) {
            return;
        }
        BlockRenderDispatcher dispatcher = Minecraft.getInstance().getBlockRenderer();
        BakedModel model = dispatcher.getBlockModel(state);
        ModelData data = model.getModelData(view, pos, state, ModelData.EMPTY);
        long seed = state.getSeed(pos); // blocks like stone are turned randomly, always the same way in the same place
        for (RenderType type : model.getRenderTypes(state, RandomSource.create(seed), data)) {
            pose.pushPose();
            pose.translate(pos.getX() - origin.getX() + 0.5F, pos.getY() - origin.getY() + 0.5F, pos.getZ() - origin.getZ() + 0.5F);
            pose.scale(SIZE, SIZE, SIZE);
            pose.translate(-0.5F, -0.5F, -0.5F);
            // "true" leaves out the sides that are hidden by a neighbour.
            dispatcher.getModelRenderer().tesselateBlock(view, model, state, pos, pose, builder, true,
                    RandomSource.create(), seed, OverlayTexture.NO_OVERLAY, data, type);
            pose.popPose();
        }
    }

    private static void draw(RenderLevelStageEvent event) {
        Vec3 camera = event.getCamera().getPosition();
        Matrix4f view = new Matrix4f(event.getModelViewMatrix()).translate(
                (float) (origin.getX() - camera.x), (float) (origin.getY() - camera.y), (float) (origin.getZ() - camera.z));

        RenderType.solid().setupRenderState(); // the block textures and lighting
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        // The shader for blocks with holes. The normal one would make the holes in glass or leaves hide what is behind them.
        RenderSystem.setShader(GameRenderer::getRendertypeCutoutShader);
        ShaderInstance shader = RenderSystem.getShader();
        if (shader.CHUNK_OFFSET != null) {
            shader.CHUNK_OFFSET.set(0F, 0F, 0F); // may be left over from drawing the world
        }
        RenderSystem.setShaderColor(1, 1, 1, ClientConfig.previewOpacity());

        // First draw only the distances, then the colors of whatever is in front. Otherwise you would see the back of a
        // ghost through its front, which quickly gets confusing.
        mesh.bind();
        RenderSystem.colorMask(false, false, false, false);
        mesh.drawWithShader(view, event.getProjectionMatrix(), shader);
        RenderSystem.colorMask(true, true, true, true);
        mesh.drawWithShader(view, event.getProjectionMatrix(), shader);
        VertexBuffer.unbind();

        RenderSystem.setShaderColor(1, 1, 1, 1);
        RenderSystem.disableBlend();
        RenderType.solid().clearRenderState();
    }
}
