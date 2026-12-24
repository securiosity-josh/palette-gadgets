package com.joshuaberry.palettegadgets.client;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import org.joml.Vector3f;

import com.joshuaberry.palettegadgets.area.Gradient;
import com.joshuaberry.palettegadgets.item.AnchoredGadgetItem;
import com.joshuaberry.palettegadgets.item.ArrayLayout;
import com.joshuaberry.palettegadgets.item.BlockPlan;
import com.joshuaberry.palettegadgets.item.GadgetAction;
import com.joshuaberry.palettegadgets.item.GadgetSettings;
import com.joshuaberry.palettegadgets.item.GradientGadgetItem;
import com.joshuaberry.palettegadgets.item.GradientPoints;
import com.joshuaberry.palettegadgets.item.PaletteGadgetItem;
import com.joshuaberry.palettegadgets.item.PolarArrayGadgetItem;
import com.joshuaberry.palettegadgets.item.RingGadgetItem;
import com.joshuaberry.palettegadgets.item.RingSettings;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.network.chat.Component;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RenderGuiEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;

/** While holding a gadget with a fixed shape: particles on the points that are set, the outline, and what it needs. */
final class ShapePreview {
    private static final int TICKS_BETWEEN_COUNTS = 10;
    private static final int MAX_LISTED_BLOCKS = 10;
    private static final Vector3f CENTER_COLOR = new Vector3f(1, 1, 1);
    private static final Vector3f START_COLOR = new Vector3f(0.2F, 1, 0.3F);
    private static final Vector3f END_COLOR = new Vector3f(1, 0.35F, 0.1F);
    private static final DustParticleOptions CENTER_MARKER = new DustParticleOptions(new Vector3f(1, 0.8F, 0.3F), 1);
    /** Keeps lines just off the blocks, so they don't flicker against them. */
    private static final float OFFSET = 0.003F;

    /** Outlining something with more edges than this would be slow, and just a tangle of lines. */
    private static final int MAX_EDGES = 6000;

    /** One block side on the edge of the shape, seen from above, relative to the center block. */
    private record Edge(float x1, float z1, float x2, float z2) {}

    private static ItemStack tool = ItemStack.EMPTY;
    private static Optional<BlockPos> center = Optional.empty();
    private static Optional<AABB> box = Optional.empty();
    private static boolean exchange;
    /** Whether the box is only what gets copied, and not what will change. */
    private static boolean copying;
    private static AnchoredGadgetItem.Forecast forecast;
    private static long countMillis;
    private static Optional<Gradient> gradient = Optional.empty();
    private static int ticksUntilCount;

    /** The shape the edges belong to, so they are only worked out again when it changes. */
    private static Object edgesOf;
    private static List<Edge> edges = List.of();
    private static float bottom;
    private static float top;

    private ShapePreview() {}

    static void tick(LocalPlayer player) {
        InteractionHand hand = player == null || player.isSpectator() ? null : handWithTool(player);
        if (hand == null) {
            tool = ItemStack.EMPTY;
            center = Optional.empty();
            box = Optional.empty();
            gradient = Optional.empty();
            forecast = null;
            return;
        }
        ItemStack held = player.getItemInHand(hand);
        boolean changed = !ItemStack.isSameItemSameComponents(held, tool);
        tool = held.copy();
        AnchoredGadgetItem item = (AnchoredGadgetItem) held.getItem();
        exchange = item.action(held) == GadgetAction.EXCHANGE;
        // Counting looks at every block of the shape. If that is quick, do it whenever something changes, and otherwise less often
        // for bigger shapes, so that it takes at most a small part of the time.
        ticksUntilCount--;
        if (ticksUntilCount <= 0 || changed && countMillis < 3) {
            ticksUntilCount = TICKS_BETWEEN_COUNTS + (int) Math.min(countMillis, 60);
            long start = System.nanoTime();
            forecast = item.forecast(player, hand, held);
            countMillis = (System.nanoTime() - start) / 1_000_000;
        }
        copying = item instanceof PolarArrayGadgetItem;
        if (copying) {
            gradient = Optional.empty();
            tickArray(player, held);
        } else if (item instanceof RingGadgetItem) {
            box = Optional.empty();
            gradient = Optional.empty();
            tickRing(player, held);
        } else {
            center = Optional.empty();
            tickGradient(player, held);
        }
    }

    /** What a click would do, or null when no such tool is held. The same object until it is worked out again. */
    static AnchoredGadgetItem.Forecast forecast() {
        return forecast;
    }

    private static void tickRing(LocalPlayer player, ItemStack held) {
        center = RingGadgetItem.center(player.level(), held);
        RingSettings settings = GadgetSettings.of(held).ring();
        if (!settings.shape().equals(edgesOf)) {
            edgesOf = settings.shape();
            edges = findEdges(settings.shape().positions(BlockPos.ZERO, 1));
        }
        bottom = 0;
        top = settings.height();
        markCenter(player);
    }

    /** The region to copy, the center, and around the copies an outline as high as the region. */
    private static void tickArray(LocalPlayer player, ItemStack held) {
        center = RingGadgetItem.center(player.level(), held);
        box = cornersOf(GradientGadgetItem.points(player.level(), held));
        Optional<ArrayLayout> layout = PolarArrayGadgetItem.layout(player.level(), held);
        if (layout.isEmpty() || center.isEmpty()) {
            edgesOf = null;
            edges = List.of();
        } else if (layout.get() != edgesOf) {
            edgesOf = layout.get();
            BlockPos middle = center.get();
            edges = findEdges(layout.get().blocks().keySet().stream()
                    .map(pos -> new BlockPos(pos.getX() - middle.getX(), 0, pos.getZ() - middle.getZ())).distinct().toList());
            bottom = layout.get().bounds().map(bounds -> bounds.minY() - middle.getY()).orElse(0);
            top = layout.get().bounds().map(bounds -> bounds.maxY() + 1 - middle.getY()).orElse(0);
        }
        markCenter(player);
    }

    private static void markCenter(LocalPlayer player) {
        if (player.tickCount % 3 == 0) {
            center.ifPresent(pos -> addMarker(player, pos, CENTER_MARKER));
        }
    }

    private static void tickGradient(LocalPlayer player, ItemStack held) {
        Optional<GradientPoints> points = GradientGadgetItem.points(player.level(), held);
        box = cornersOf(points);
        gradient = points.flatMap(set -> set.gradient(GadgetSettings.of(held).gradient()));
    }

    /** With only one corner, just that block. */
    private static Optional<AABB> cornersOf(Optional<GradientPoints> points) {
        return points.flatMap(GradientPoints::area).map(AABB::of).or(() -> points.flatMap(GradientPoints::corner1).map(AABB::new));
    }

    private static InteractionHand handWithTool(LocalPlayer player) {
        for (InteractionHand hand : InteractionHand.values()) {
            if (player.getItemInHand(hand).getItem() instanceof PaletteGadgetItem item) {
                return item instanceof AnchoredGadgetItem ? hand : null; // the settings menu also uses the first tool only
            }
        }
        return null;
    }

    private static void addMarker(LocalPlayer player, BlockPos pos, DustParticleOptions marker) {
        RandomSource random = player.getRandom();
        // "true" shows it from far away too. Only this player sees it.
        player.level().addParticle(marker, true, pos.getX() + 0.2 + 0.6 * random.nextDouble(),
                pos.getY() + 1.1 + 0.3 * random.nextDouble(), pos.getZ() + 0.2 + 0.6 * random.nextDouble(), 0, 0.02, 0);
    }

    private static List<Edge> findEdges(List<BlockPos> layer) {
        Set<BlockPos> blocks = new HashSet<>(layer);
        List<Edge> found = new ArrayList<>();
        for (BlockPos pos : layer) {
            for (Direction side : Direction.Plane.HORIZONTAL) {
                int dx = side.getStepX();
                int dz = side.getStepZ();
                if (blocks.contains(pos.relative(side))) {
                    continue; // hidden between two blocks
                }
                float x = pos.getX() + 0.5F + dx * (0.5F + OFFSET);
                float z = pos.getZ() + 0.5F + dz * (0.5F + OFFSET);
                // From the middle of the side, go half a block both ways along it.
                found.add(new Edge(x - dz * 0.5F, z - dx * 0.5F, x + dz * 0.5F, z + dx * 0.5F));
            }
        }
        return found.size() > MAX_EDGES ? List.of() : found;
    }

    static void render(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES || center.isEmpty() && box.isEmpty()) {
            return;
        }
        Vec3 camera = event.getCamera().getPosition();
        MultiBufferSource.BufferSource buffers = Minecraft.getInstance().renderBuffers().bufferSource();
        VertexConsumer lines = buffers.getBuffer(RenderType.lines());
        PoseStack pose = event.getPoseStack();
        pose.pushPose();
        pose.translate(-camera.x, -camera.y, -camera.z);
        box.ifPresent(area -> LevelRenderer.renderLineBox(pose, lines, area.inflate(OFFSET),
                copying || exchange ? 1.0F : 0.3F, copying || !exchange ? 1.0F : 0.75F, copying ? 1.0F : 0.3F, 0.8F));
        // Outlines instead of particles, because these blocks are often inside a wall or floor.
        gradient.ifPresent(fade -> {
            renderMarker(pose, lines, fade.start(), fade.radial() ? CENTER_COLOR : START_COLOR);
            if (!fade.radial()) {
                renderMarker(pose, lines, fade.end(), END_COLOR);
            }
        });
        center.ifPresent(pos -> {
            pose.translate(pos.getX(), pos.getY(), pos.getZ());
            renderEdges(pose.last(), lines);
        });
        pose.popPose();
        buffers.endBatch(RenderType.lines());
    }

    private static void renderMarker(PoseStack pose, VertexConsumer lines, BlockPos pos, Vector3f color) {
        // Three boxes in each other look like one thick line.
        for (int i = 1; i <= 3; i++) {
            LevelRenderer.renderLineBox(pose, lines, new AABB(pos).inflate(OFFSET + 0.015 * i), color.x, color.y, color.z, 1);
        }
    }

    private static void renderEdges(PoseStack.Pose pose, VertexConsumer lines) {
        float bottom = ShapePreview.bottom - OFFSET;
        float top = ShapePreview.top + OFFSET;
        for (Edge edge : edges) {
            line(pose, lines, edge.x1, bottom, edge.z1, edge.x2, bottom, edge.z2);
            line(pose, lines, edge.x1, top, edge.z1, edge.x2, top, edge.z2);
            line(pose, lines, edge.x1, bottom, edge.z1, edge.x1, top, edge.z1);
            line(pose, lines, edge.x2, bottom, edge.z2, edge.x2, top, edge.z2);
        }
    }

    /** Lines need their direction as the "normal", because Minecraft uses it to give them a width. */
    private static void line(PoseStack.Pose pose, VertexConsumer lines, float x1, float y1, float z1, float x2, float y2, float z2) {
        Vector3f direction = new Vector3f(x2 - x1, y2 - y1, z2 - z1).normalize();
        for (int end = 0; end < 2; end++) {
            lines.addVertex(pose, end == 0 ? x1 : x2, end == 0 ? y1 : y2, end == 0 ? z1 : z2)
                    .setColor(exchange ? 1.0F : 0.3F, exchange ? 0.75F : 1.0F, 0.3F, 0.8F)
                    .setNormal(pose, direction.x, direction.y, direction.z);
        }
    }

    /** Under the crosshair, when no menu is open. */
    static void renderText(RenderGuiEvent.Post event) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.screen == null && !minecraft.options.hideGui) {
            drawText(event.getGuiGraphics(), event.getGuiGraphics().guiWidth() / 2, event.getGuiGraphics().guiHeight() / 2 + 14);
            drawNeeds(event.getGuiGraphics(), minecraft);
        }
    }

    /** Down the left side: each block, how many it takes, and how many the player has if that is too few. */
    private static void drawNeeds(GuiGraphics graphics, Minecraft minecraft) {
        if (forecast == null || forecast.needs().isEmpty()) {
            return;
        }
        boolean free = minecraft.player.hasInfiniteMaterials();
        int shown = Math.min(forecast.needs().size(), MAX_LISTED_BLOCKS);
        int y = graphics.guiHeight() / 2 - shown * 9;
        for (BlockPlan.Need need : forecast.needs().subList(0, shown)) {
            boolean tooFew = !free && need.held() < need.needed();
            graphics.renderItem(new ItemStack(BuiltInRegistries.ITEM.get(need.block())), 6, y);
            Component amount = tooFew
                    ? Component.translatable("message.palettegadgets.need_short", need.needed(), need.held())
                    : Component.literal(String.valueOf(need.needed()));
            graphics.drawString(minecraft.font, amount, 26, y + 4, tooFew ? 0xFF7070 : 0xFFFFFF);
            y += 18;
        }
        if (forecast.needs().size() > shown) {
            graphics.drawString(minecraft.font, Component.translatable("message.palettegadgets.need_more", forecast.needs().size() - shown), 6, y + 2, 0xA0A0A0);
        }
    }

    /** The number of blocks, or in red why it won't work. */
    static void drawText(GuiGraphics graphics, int x, int y) {
        if (forecast == null) {
            return;
        }
        String count = String.format("%,d", forecast.blocks());
        Component blocks = !exchange ? Component.translatable("message.palettegadgets.blocks.place", count)
                : forecast.only().map(only -> Component.translatable("message.palettegadgets.blocks.exchange_only", count, only))
                        .orElseGet(() -> Component.translatable("message.palettegadgets.blocks.exchange", count));
        graphics.drawCenteredString(Minecraft.getInstance().font, forecast.problem().orElse(blocks), x, y,
                forecast.problem().isPresent() ? 0xFF7070 : forecast.blocks() == 0 ? 0xA0A0A0 : 0x62E07F);
    }
}
