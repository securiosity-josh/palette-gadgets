package com.joshuaberry.palettegadgets.client;

import java.util.Map;
import java.util.Optional;
import java.util.OptionalDouble;
import java.util.OptionalInt;

import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector4f;

import com.joshuaberry.palettegadgets.PaletteGadgets;
import com.joshuaberry.palettegadgets.item.AnchoredGadgetItem;
import com.joshuaberry.palettegadgets.item.PaletteGadgetItem;
import com.mojang.blaze3d.buffers.GpuBuffer;
import com.mojang.blaze3d.buffers.GpuBufferSlice;
import com.mojang.blaze3d.pipeline.BlendFunction;
import com.mojang.blaze3d.pipeline.ColorTargetState;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.systems.RenderPass;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.FilterMode;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexFormat;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.block.BlockStateModelSet;
import net.minecraft.client.renderer.block.ModelBlockRenderer;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RegisterRenderPipelinesEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;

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

    // A pipeline is everything the graphics card needs to know about how to draw. These two draw blocks like Minecraft does, but
    // the first only fills in the distances, and the second lets the world shine through.
    private static final RenderPipeline DISTANCE = pipeline("ghost_distance", new ColorTargetState(Optional.empty(), ColorTargetState.WRITE_NONE));
    private static final RenderPipeline COLOR = pipeline("ghost_color", new ColorTargetState(BlendFunction.TRANSLUCENT));

    private static Map<BlockPos, BlockState> shown = Map.of();
    private static ClientLevel shownIn;
    private static AnchoredGadgetItem.Forecast shownForecast;
    private static int quietTicks;
    private static BlockPos quietAt = BlockPos.ZERO;

    private static GpuBuffer mesh;
    private static int indexCount;
    /** The mesh is relative to this block, because numbers on the graphics card get imprecise far from the world's center. */
    private static BlockPos origin = BlockPos.ZERO;
    private static boolean outdated;

    private GhostBlocks() {}

    private static RenderPipeline pipeline(String name, ColorTargetState colors) {
        return RenderPipeline.builder(RenderPipelines.BLOCK_SNIPPET)
                .withLocation(Identifier.fromNamespaceAndPath(PaletteGadgets.MOD_ID, "pipeline/" + name))
                .withShaderDefine("ALPHA_CUTOUT", 0.1F) // or the holes in glass or leaves would hide what is behind them
                .withColorTargetState(colors)
                .build();
    }

    static void registerPipelines(RegisterRenderPipelinesEvent event) {
        event.registerPipeline(DISTANCE);
        event.registerPipeline(COLOR);
    }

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
            if (player.getCooldowns().isOnCooldown(stack)) { // every exchange ends with one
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

    static void render(RenderLevelStageEvent.AfterTranslucentParticles event) {
        if (outdated) {
            outdated = false;
            rebuild();
        }
        if (mesh != null) {
            draw(event.getLevelRenderState().cameraRenderState.pos);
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
            addBlocks(builder);
            try (MeshData data = builder.build()) {
                if (data != null) { // null if none of the blocks have a model
                    indexCount = data.drawState().indexCount();
                    mesh = RenderSystem.getDevice().createBuffer(() -> "Palette Gadgets preview", GpuBuffer.USAGE_VERTEX, data.vertexBuffer());
                }
            }
        }
    }

    private static void addBlocks(BufferBuilder builder) {
        Minecraft minecraft = Minecraft.getInstance();
        BlockStateModelSet models = minecraft.getModelManager().getBlockStateModelSet();
        // "true" leaves out the sides that are hidden by a neighbour.
        ModelBlockRenderer renderer = new ModelBlockRenderer(minecraft.options.ambientOcclusion().get(), true, minecraft.getBlockColors());
        GhostView view = new GhostView(shownIn, shown);
        PoseStack pose = new PoseStack();
        shown.forEach((pos, state) -> {
            if (state.getRenderShape() != RenderShape.MODEL) {
                return;
            }
            pose.pushPose();
            pose.translate(pos.getX() - origin.getX() + 0.5F, pos.getY() - origin.getY() + 0.5F, pos.getZ() - origin.getZ() + 0.5F);
            pose.scale(SIZE, SIZE, SIZE);
            pose.translate(-0.5F, -0.5F, -0.5F);
            // The seed is because blocks like stone are turned randomly, always the same way in the same place.
            renderer.tesselateBlock((x, y, z, quad, instance) -> {
                pose.pushPose();
                pose.translate(x, y, z);
                builder.putBakedQuad(pose.last(), quad, instance);
                pose.popPose();
            }, 0, 0, 0, view, pos, state, models.get(state), state.getSeed(pos));
            pose.popPose();
        });
    }

    private static void draw(Vec3 camera) {
        Minecraft minecraft = Minecraft.getInstance();
        GpuBufferSlice transforms = RenderSystem.getDynamicUniforms().writeTransform(RenderSystem.getModelViewMatrix(),
                new Vector4f(1, 1, 1, ClientConfig.previewOpacity()),
                new Vector3f((float) (origin.getX() - camera.x), (float) (origin.getY() - camera.y), (float) (origin.getZ() - camera.z)),
                new Matrix4f());
        // Says which corners make up each triangle. It's the same for everything made of four-sided pieces, so Minecraft shares one.
        RenderSystem.AutoStorageIndexBuffer indices = RenderSystem.getSequentialBuffer(VertexFormat.Mode.QUADS);
        GpuBuffer indexBuffer = indices.getBuffer(indexCount);
        RenderTarget target = minecraft.getMainRenderTarget();
        try (RenderPass pass = RenderSystem.getDevice().createCommandEncoder().createRenderPass(() -> "Palette Gadgets preview",
                target.getColorTextureView(), OptionalInt.empty(), target.getDepthTextureView(), OptionalDouble.empty())) {
            // First draw only the distances, then the colors of whatever is in front. Otherwise you would see the back of a
            // ghost through its front, which quickly gets confusing.
            for (RenderPipeline pipeline : new RenderPipeline[] {DISTANCE, COLOR}) {
                pass.setPipeline(pipeline);
                RenderSystem.bindDefaultUniforms(pass);
                pass.setUniform("DynamicTransforms", transforms);
                pass.bindTexture("Sampler0", minecraft.getTextureManager().getTexture(TextureAtlas.LOCATION_BLOCKS).getTextureView(),
                        RenderSystem.getSamplerCache().getClampToEdge(FilterMode.NEAREST, true));
                pass.bindTexture("Sampler2", minecraft.gameRenderer.lightmap(), RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR));
                pass.setVertexBuffer(0, mesh);
                pass.setIndexBuffer(indexBuffer, indices.type());
                pass.drawIndexed(0, 0, indexCount, 1);
            }
        }
    }
}
