package com.joshuaberry.builderstools.item;

import java.util.List;
import java.util.function.Predicate;

import com.joshuaberry.builderstools.area.FlatArea;
import com.joshuaberry.builderstools.placement.BlockExchanger;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.phys.BlockHitResult;

/** Swaps existing blocks for others. */
public class TexturiserItem extends PaletteToolItem {
    public TexturiserItem(Properties properties) {
        super(properties);
    }

    @Override
    public ToolAction action(ItemStack tool) {
        return ToolAction.EXCHANGE;
    }

    @Override
    public List<BlockPos> findTargets(Level level, Player player, InteractionHand hand, ItemStack tool, BlockHitResult hit) {
        BlockPos center = hit.getBlockPos();
        ToolSettings settings = ToolSettings.of(tool);
        if (!BlockExchanger.canExchangeAt(level, player, center, settings.fluids())) {
            return List.of();
        }
        Direction side = hit.getDirection();
        Block clicked = level.getBlockState(center).getBlock();
        Predicate<BlockPos> matches = pos -> (settings.fuzzy() || level.getBlockState(pos).is(clicked))
                && BlockExchanger.canExchangeAt(level, player, pos, settings.fluids())
                && BlockExchanger.isExposed(level, pos, side);
        int size = settings.area();
        return settings.connected()
                ? FlatArea.connected(center, side.getAxis(), size, matches)
                : FlatArea.square(center, side.getAxis(), size).stream().filter(matches).toList();
    }

    @Override
    protected void onNoTargets(Player player, ItemStack tool) {
        player.displayClientMessage(Component.translatable("message.builderstools.cannot_exchange"), true);
    }
}
