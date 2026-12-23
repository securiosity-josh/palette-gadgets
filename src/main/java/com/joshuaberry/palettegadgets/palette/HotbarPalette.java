package com.joshuaberry.palettegadgets.palette;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;

/** Reads the block items in a player's hotbar as a weighted palette. */
public final class HotbarPalette {
    private HotbarPalette() {}

    /**
     * Returns one entry per hotbar slot holding a block item, weighted by stack size. The entries hold the live
     * stacks, not copies, so using one up changes the player's inventory. Call this again after each placement to
     * get up-to-date weights.
     */
    public static List<WeightedEntry<ItemStack>> read(Inventory inventory) {
        List<WeightedEntry<ItemStack>> entries = new ArrayList<>();
        // Slots 0-8 of a player inventory are the hotbar (shown as 1-9 in-game).
        for (int slot = 0; slot < Inventory.getSelectionSize(); slot++) {
            ItemStack stack = inventory.getItem(slot);
            if (!stack.isEmpty() && stack.getItem() instanceof BlockItem) {
                entries.add(new WeightedEntry<>(stack, stack.getCount()));
            }
        }
        return entries;
    }
}
