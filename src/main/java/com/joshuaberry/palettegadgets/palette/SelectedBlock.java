package com.joshuaberry.palettegadgets.palette;

import java.util.Optional;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;

/**
 * The single block a tool uses when random mode is off. Stored by id, for the same reason as in {@link LockedPalette}.
 * Unlike the random mix, it can come from anywhere the player carries it, not only the hotbar.
 */
public final class SelectedBlock {
    private SelectedBlock() {}

    /** The item for a block in the world, the same one pick block (middle-click) would give, if it can be placed. */
    public static Optional<ResourceLocation> fromWorld(Level level, Player player, BlockHitResult hit) {
        BlockPos pos = hit.getBlockPos();
        // NeoForge: this version of the method takes the player and exact spot, which some modded blocks need.
        Item item = level.getBlockState(pos).getCloneItemStack(hit, level, pos, player).getItem();
        return item instanceof BlockItem ? Optional.of(BuiltInRegistries.ITEM.getKey(item)) : Optional.empty();
    }
}
