package com.joshuaberry.builderstools.item;

import java.util.List;
import java.util.Optional;

import com.joshuaberry.builderstools.registry.ModDataComponents;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.phys.BlockHitResult;

/** Builds rings, discs and cylinders around a center block, or swaps the blocks that are already there. */
public class RingToolItem extends AnchoredToolItem {
    /** The name of Minecraft's own pick block key, normally middle-click. */
    private static final String PICK_KEY_NAME = "key.pickItem";

    public RingToolItem(Properties properties) {
        super(properties);
    }

    @Override
    public ToolAction action(ItemStack tool) {
        return ToolSettings.of(tool).ring().exchange() ? ToolAction.EXCHANGE : ToolAction.BUILD;
    }

    /** The center, if it has been set in this dimension. */
    public static Optional<BlockPos> center(Level level, ItemStack tool) {
        return Optional.ofNullable(tool.get(ModDataComponents.RING_CENTER))
                .filter(center -> center.dimension() == level.dimension())
                .map(GlobalPos::pos);
    }

    @Override
    protected boolean onSneakClick(ServerLevel level, Player player, ItemStack tool, BlockHitResult hit) {
        BlockPos center = hit.getBlockPos().immutable();
        tool.set(ModDataComponents.RING_CENTER, GlobalPos.of(level.dimension(), center));
        player.displayClientMessage(Component.translatable("message.builderstools.ring.center_set", center.toShortString()), true);
        return true;
    }

    @Override
    protected Optional<Component> findMissing(Level level, ItemStack tool) {
        return center(level, tool).isPresent() ? Optional.empty() : Optional.of(Component.translatable(tool.has(ModDataComponents.RING_CENTER)
                ? "message.builderstools.ring.other_dimension"
                : "tooltip.builderstools.ring.set_center"));
    }

    @Override
    public Optional<BoundingBox> bounds(Level level, ItemStack tool) {
        RingSettings ring = ToolSettings.of(tool).ring();
        int radius = ring.shape().radius();
        return center(level, tool).map(center -> BoundingBox.fromCorners(
                center.offset(-radius, 0, -radius), center.offset(radius, ring.height() - 1, radius)));
    }

    @Override
    protected List<BlockPos> positions(Level level, ItemStack tool) {
        RingSettings ring = ToolSettings.of(tool).ring();
        return ring.shape().positions(center(level, tool).orElseThrow(), ring.height());
    }

    @Override
    protected void onNoTargets(Player player, ItemStack tool) {
        player.displayClientMessage(Component.translatable(action(tool) == ToolAction.EXCHANGE
                ? nothingToSwap(tool)
                : "message.builderstools.ring.nothing_to_build"), true);
    }

    @Override
    public Component pickHint() {
        return Component.translatable("tooltip.builderstools.ring.pick", Component.keybind(PICK_KEY_NAME));
    }

    @Override
    protected void addDetails(ItemStack tool, List<Component> lines) {
        RingSettings ring = ToolSettings.of(tool).ring();
        lines.add(Component.translatable("tooltip.builderstools.ring.size", ring.diameter(), ring.thickness(), ring.height())
                .withStyle(ChatFormatting.GRAY));
        lines.add(Component.translatable(ring.exchange() ? "tooltip.builderstools.exchange" : "tooltip.builderstools.place")
                .withStyle(ChatFormatting.GRAY));
        GlobalPos center = tool.get(ModDataComponents.RING_CENTER);
        if (center != null) {
            lines.add(Component.translatable("tooltip.builderstools.ring.center", center.pos().toShortString()).withStyle(ChatFormatting.GOLD));
        }
        lines.add(Component.translatable("tooltip.builderstools.ring.set_center").withStyle(ChatFormatting.GRAY));
    }
}
