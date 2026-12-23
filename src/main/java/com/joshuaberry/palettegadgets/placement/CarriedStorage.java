package com.joshuaberry.palettegadgets.placement;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.items.IItemHandler;

/**
 * The items a player carries that store other items, such as backpacks and pocket storage. Server only.
 *
 * <p>They are found through a capability, NeoForge's way for mods to offer something without knowing each other: any
 * item that provides {@link Capabilities.ItemHandler#ITEM} can be filled and emptied, whichever mod it is from.
 */
public final class CarriedStorage {
    private CarriedStorage() {}

    /**
     * Adds to storage that already holds this item. Never starts a new entry, so nothing fills up with things the
     * player didn't choose to keep there.
     *
     * @return what didn't fit
     */
    public static ItemStack insert(Player player, ItemStack stack) {
        ItemStack left = stack.copy();
        for (IItemHandler storage : find(player)) {
            for (int slot = 0; slot < storage.getSlots() && !left.isEmpty(); slot++) {
                if (ItemStack.isSameItemSameComponents(storage.getStackInSlot(slot), left)) {
                    left = storage.insertItem(slot, left, false);
                }
            }
        }
        return left;
    }

    /**
     * Takes out up to this many of the item.
     *
     * @param simulate true to only find out how many could be taken
     * @return how many were taken
     */
    public static int extract(Player player, ItemStack wanted, int amount, boolean simulate) {
        int taken = 0;
        for (IItemHandler storage : find(player)) {
            for (int slot = 0; slot < storage.getSlots() && taken < amount; slot++) {
                if (ItemStack.isSameItemSameComponents(storage.getStackInSlot(slot), wanted)) {
                    taken += storage.extractItem(slot, amount - taken, simulate).getCount();
                }
            }
        }
        return taken;
    }

    /** Takes out one of an item, whatever its other properties, such as a custom name. */
    static Optional<FoundBlock> take(Player player, Item item) {
        for (IItemHandler storage : find(player)) {
            for (int slot = 0; slot < storage.getSlots(); slot++) {
                if (storage.getStackInSlot(slot).is(item)) {
                    ItemStack taken = storage.extractItem(slot, 1, false);
                    if (!taken.isEmpty()) {
                        return Optional.of(new FoundBlock(taken, storage, slot));
                    }
                }
            }
        }
        return Optional.empty();
    }

    static int count(Player player, Item item) {
        long count = 0;
        for (IItemHandler storage : find(player)) {
            for (int slot = 0; slot < storage.getSlots(); slot++) {
                ItemStack stack = storage.getStackInSlot(slot);
                count += stack.is(item) ? stack.getCount() : 0;
            }
        }
        return (int) Math.min(count, Integer.MAX_VALUE / 2); // leaves room to add the inventory
    }

    private static List<IItemHandler> find(Player player) {
        Inventory inventory = player.getInventory();
        List<IItemHandler> found = new ArrayList<>();
        for (int slot = 0; slot < inventory.getContainerSize(); slot++) {
            ItemStack stack = inventory.getItem(slot);
            // Stacked containers share their contents, so adding one item would add it to every one of them.
            if (stack.getCount() == 1) {
                IItemHandler storage = stack.getCapability(Capabilities.ItemHandler.ITEM);
                if (storage != null) {
                    found.add(storage);
                }
            }
        }
        return found;
    }
}
