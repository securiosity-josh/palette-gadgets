package com.joshuaberry.palettegadgets.undo;

import java.util.List;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;

/**
 * One block changed by a tool, with everything needed to reverse it exactly.
 *
 * @param side   the side that was clicked, used for the animation
 * @param spent  the item the player used; empty if it was free, as in creative mode
 * @param gained what the player got for the old block
 */
public record Change(BlockPos pos, Direction side, BlockState before, BlockState after, ItemStack spent, List<ItemStack> gained) {}
