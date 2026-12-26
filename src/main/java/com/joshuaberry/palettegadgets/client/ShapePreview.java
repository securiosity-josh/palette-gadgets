package com.joshuaberry.palettegadgets.client;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import com.joshuaberry.palettegadgets.area.Gradient;
import com.joshuaberry.palettegadgets.area.RingShape;
import com.joshuaberry.palettegadgets.item.AnchoredGadgetItem;
import com.joshuaberry.palettegadgets.item.BlockPlan;
import com.joshuaberry.palettegadgets.item.GadgetAction;
import com.joshuaberry.palettegadgets.item.GadgetSettings;
import com.joshuaberry.palettegadgets.item.GradientGadgetItem;
import com.joshuaberry.palettegadgets.item.GradientPoints;
import com.joshuaberry.palettegadgets.item.PaletteGadgetItem;
import com.joshuaberry.palettegadgets.item.RingGadgetItem;
import com.joshuaberry.palettegadgets.item.RingSettings;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.network.chat.Component;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.client.event.RenderGuiEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;

/** While holding the Ring Gadget or Gradient Gadget: particles on the points that are set, the outline, and what it needs. */
final class ShapePreview {
    private static final int TICKS_BETWEEN_COUNTS = 10;
    private static final int MAX_LISTED_BLOCKS = 10;
    private static final int CENTER_COLOR = 0xFFFFFFFF;
    private static final int START_COLOR = 0xFF33FF4D;
    private static final int END_COLOR = 0xFFFF591A;
    private static final DustParticleOptions CENTER_MARKER = new DustParticleOptions(0xFFCC4D, 1);
    /** Keeps lines just off the blocks, so they don't flicker against them. */
    private static final float OFFSET = 0.003F;

    /** One block side on the edge of the ring, seen from above, relative to the center block. */
    private record Edge(float x1, float z1, float x2, float z2) {}

    private static ItemStack tool = ItemStack.EMPTY;
    private static Optional<BlockPos> center = Optional.empty();
    private static RingSettings settings = RingSettings.DEFAULT;
    private static Optional<AABB> box = Optional.empty();
    private static boolean exchange;
    private static AnchoredGadgetItem.Forecast forecast;
    private static long countMillis;
    private static Optional<Gradient> gradient = Optional.empty();
    private static int ticksUntilCount;

    private static RingShape edgesOf;
    private static List<Edge> edges = List.of();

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
        if (item instanceof RingGadgetItem) {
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
        settings = GadgetSettings.of(held).ring();
        if (!settings.shape().equals(edgesOf)) {
            edgesOf = settings.shape();
            edges = findEdges(edgesOf);
        }
        if (player.tickCount % 3 == 0) {
            center.ifPresent(pos -> addMarker(player, pos, CENTER_MARKER));
        }
    }

    private static void tickGradient(LocalPlayer player, ItemStack held) {
        Optional<GradientPoints> points = GradientGadgetItem.points(player.level(), held);
        // With only one corner, outline just that block.
        box = points.flatMap(GradientPoints::area).map(AABB::of).or(() -> points.flatMap(GradientPoints::corner1).map(AABB::new));
        gradient = points.flatMap(set -> set.gradient(GadgetSettings.of(held).gradient()));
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
        player.level().addParticle(marker, true, true, pos.getX() + 0.2 + 0.6 * random.nextDouble(),
                pos.getY() + 1.1 + 0.3 * random.nextDouble(), pos.getZ() + 0.2 + 0.6 * random.nextDouble(), 0, 0.02, 0);
    }

    private static List<Edge> findEdges(RingShape ring) {
        List<Edge> found = new ArrayList<>();
        for (BlockPos pos : ring.positions(BlockPos.ZERO, 1)) {
            for (Direction side : Direction.Plane.HORIZONTAL) {
                int dx = side.getStepX();
                int dz = side.getStepZ();
                if (ring.contains(pos.getX() + dx, pos.getZ() + dz)) {
                    continue; // hidden between two blocks
                }
                float x = pos.getX() + 0.5F + dx * (0.5F + OFFSET);
                float z = pos.getZ() + 0.5F + dz * (0.5F + OFFSET);
                // From the middle of the side, go half a block both ways along it.
                found.add(new Edge(x - dz * 0.5F, z - dx * 0.5F, x + dz * 0.5F, z + dx * 0.5F));
            }
        }
        return found;
    }

    static void render(RenderLevelStageEvent.AfterTranslucentParticles event) {
        if (center.isEmpty() && box.isEmpty()) {
            return;
        }
        Lines.draw(event, (pose, lines) -> {
            box.ifPresent(area -> Lines.box(pose.last(), lines, area.inflate(OFFSET), exchange ? Lines.EXCHANGE : Lines.PLACE));
            // Outlines instead of particles, because these blocks are often inside a wall or floor.
            gradient.ifPresent(fade -> {
                renderMarker(pose, lines, fade.start(), fade.radial() ? CENTER_COLOR : START_COLOR);
                if (!fade.radial()) {
                    renderMarker(pose, lines, fade.end(), END_COLOR);
                }
            });
            center.ifPresent(pos -> {
                pose.translate(pos.getX(), pos.getY(), pos.getZ());
                renderRing(pose.last(), lines);
            });
        });
    }

    private static void renderMarker(PoseStack pose, VertexConsumer lines, BlockPos pos, int color) {
        // Three boxes in each other look like one thick line.
        for (int i = 1; i <= 3; i++) {
            Lines.box(pose.last(), lines, new AABB(pos).inflate(OFFSET + 0.015 * i), color);
        }
    }

    private static void renderRing(PoseStack.Pose pose, VertexConsumer lines) {
        int color = exchange ? Lines.EXCHANGE : Lines.PLACE;
        float bottom = -OFFSET;
        float top = settings.height() + OFFSET;
        for (Edge edge : edges) {
            Lines.line(pose, lines, edge.x1, bottom, edge.z1, edge.x2, bottom, edge.z2, color);
            Lines.line(pose, lines, edge.x1, top, edge.z1, edge.x2, top, edge.z2, color);
            Lines.line(pose, lines, edge.x1, bottom, edge.z1, edge.x1, top, edge.z1, color);
            Lines.line(pose, lines, edge.x2, bottom, edge.z2, edge.x2, top, edge.z2, color);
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
    private static void drawNeeds(GuiGraphicsExtractor graphics, Minecraft minecraft) {
        if (forecast == null || forecast.needs().isEmpty()) {
            return;
        }
        boolean free = minecraft.player.hasInfiniteMaterials();
        int shown = Math.min(forecast.needs().size(), MAX_LISTED_BLOCKS);
        int y = graphics.guiHeight() / 2 - shown * 9;
        for (BlockPlan.Need need : forecast.needs().subList(0, shown)) {
            boolean tooFew = !free && need.held() < need.needed();
            graphics.item(new ItemStack(BuiltInRegistries.ITEM.getValue(need.block())), 6, y);
            Component amount = tooFew
                    ? Component.translatable("message.palettegadgets.need_short", need.needed(), need.held())
                    : Component.literal(String.valueOf(need.needed()));
            graphics.text(minecraft.font, amount, 26, y + 4, tooFew ? 0xFFFF7070 : 0xFFFFFFFF);
            y += 18;
        }
        if (forecast.needs().size() > shown) {
            graphics.text(minecraft.font, Component.translatable("message.palettegadgets.need_more", forecast.needs().size() - shown), 6, y + 2, 0xFFA0A0A0);
        }
    }

    /** The number of blocks, or in red why it won't work. */
    static void drawText(GuiGraphicsExtractor graphics, int x, int y) {
        if (forecast == null) {
            return;
        }
        String count = String.format("%,d", forecast.blocks());
        Component blocks = !exchange ? Component.translatable("message.palettegadgets.blocks.place", count)
                : forecast.only().map(only -> Component.translatable("message.palettegadgets.blocks.exchange_only", count, only))
                        .orElseGet(() -> Component.translatable("message.palettegadgets.blocks.exchange", count));
        graphics.centeredText(Minecraft.getInstance().font, forecast.problem().orElse(blocks), x, y,
                forecast.problem().isPresent() ? 0xFFFF7070 : forecast.blocks() == 0 ? 0xFFA0A0A0 : 0xFF62E07F);
    }
}
