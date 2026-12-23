package com.joshuaberry.palettegadgets.item;

import java.util.List;
import java.util.function.Predicate;

import com.joshuaberry.palettegadgets.area.FlatArea;
import com.joshuaberry.palettegadgets.placement.BlockExchanger;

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
public class TexturiserGadgetItem extends PaletteGadgetItem {
    public TexturiserGadgetItem(Properties properties) {
        super(properties);
    }

    @Override
    public GadgetAction action(ItemStack tool) {
        return GadgetAction.EXCHANGE;
    }

    @Override
    public List<BlockPos> findTargets(Level level, Player player, InteractionHand hand, ItemStack tool, BlockHitResult hit) {
        BlockPos center = hit.getBlockPos();
        GadgetSettings settings = GadgetSettings.of(tool);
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
        player.displayClientMessage(Component.translatable("message.palettegadgets.cannot_exchange"), true);
    }
}
