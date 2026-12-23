package com.joshuaberry.palettegadgets.palette;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/** Moves whole stacks from the player's main inventory into the hotbar. Never creates, merges or splits items. */
public final class HotbarRefill {
    private HotbarRefill() {}

    /**
     * Replaces a hotbar stack that was just used up, keeping the block in the slot it was in.
     *
     * @param emptied the used-up stack object, which is still in its slot
     * @param item    what the stack held; it must be noted beforehand, because an empty stack reports itself as air
     */
    public static void replaceEmptied(Inventory inventory, ItemStack emptied, Item item) {
        for (int slot = 0; slot < Inventory.getSelectionSize(); slot++) {
            // Compares the object itself: if another mod has already refilled the slot, leave it alone.
            if (emptied.isEmpty() && inventory.getItem(slot) == emptied) {
                moveToHotbar(inventory, slot, item);
                return;
            }
        }
    }

    /** Fetches any blocks of the palette that are not in the hotbar, as far as there are free hotbar slots. */
    public static void fetchMissing(Inventory inventory, LockedPalette palette) {
        for (WeightedEntry<ResourceLocation> entry : palette.entries()) {
            if (LockedPalette.findInHotbar(inventory, entry.value()).isPresent()) {
                continue;
            }
            for (int slot = 0; slot < Inventory.getSelectionSize(); slot++) {
                if (inventory.getItem(slot).isEmpty()) {
                    int target = slot;
                    BuiltInRegistries.ITEM.getOptional(entry.value())
                            .ifPresent(item -> moveToHotbar(inventory, target, item));
                    break;
                }
            }
        }
    }

    /** Whether every block of the palette would be in the hotbar after {@link #fetchMissing}. Changes nothing. */
    public static boolean canFetchMissing(Inventory inventory, LockedPalette palette) {
        int freeSlots = 0;
        for (int slot = 0; slot < Inventory.getSelectionSize(); slot++) {
            freeSlots += inventory.getItem(slot).isEmpty() ? 1 : 0;
        }
        for (WeightedEntry<ResourceLocation> entry : palette.entries()) {
            if (LockedPalette.findInHotbar(inventory, entry.value()).isEmpty()
                    && (--freeSlots < 0 || !isInMainInventory(inventory, entry.value()))) {
                return false;
            }
        }
        return true;
    }

    /** Whether the main inventory, not counting the hotbar, holds this block. */
    public static boolean isInMainInventory(Inventory inventory, ResourceLocation block) {
        return BuiltInRegistries.ITEM.getOptional(block).map(item -> findInMain(inventory, item) >= 0).orElse(false);
    }

    private static void moveToHotbar(Inventory inventory, int hotbarSlot, Item item) {
        int from = findInMain(inventory, item);
        if (from >= 0) {
            inventory.setItem(hotbarSlot, inventory.removeItemNoUpdate(from));
        }
    }

    private static int findInMain(Inventory inventory, Item item) {
        // Slots 9-35 are the main inventory. Later slots are armour and the off-hand, which must not be touched.
        for (int slot = Inventory.getSelectionSize(); slot < Inventory.INVENTORY_SIZE; slot++) {
            if (inventory.getItem(slot).is(item)) {
                return slot;
            }
        }
        return -1;
    }
}
