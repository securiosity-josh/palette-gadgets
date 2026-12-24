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
 * All the storage a player can reach with a gadget: first the items they carry that store other items, such as backpacks and pocket
 * storage, and then the network the gadget is linked to. Server only.
 *
 * <p>The carried ones are found through a capability, NeoForge's way for mods to offer something without knowing each other: any
 * item that provides {@link Capabilities.ItemHandler#ITEM} can be filled and emptied, whichever mod it is from.
 */
public final class CarriedStorage {
    private CarriedStorage() {}

    /** Adds to storage that already holds this item, and returns what didn't fit. */
    public static ItemStack insert(Player player, ItemStack stack) {
        ItemStack left = stack.copy();
        for (ItemStorage storage : find(player)) {
            if (!left.isEmpty()) {
                left = storage.insert(left);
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
        for (ItemStorage storage : find(player)) {
            if (taken < amount) {
                taken += storage.extract(wanted, amount - taken, simulate);
            }
        }
        return taken;
    }

    /** Takes out one of an item, whatever its other properties, such as a custom name. */
    static Optional<FoundBlock> take(Player player, Item item) {
        return find(player).stream().flatMap(storage -> storage.take(item).stream()).findFirst();
    }

    static int count(Player player, Item item) {
        long count = find(player).stream().mapToLong(storage -> storage.count(item)).sum();
        return (int) Math.min(count, Integer.MAX_VALUE / 2); // leaves room to add the inventory
    }

    private static List<ItemStorage> find(Player player) {
        Inventory inventory = player.getInventory();
        List<ItemStorage> found = new ArrayList<>();
        for (int slot = 0; slot < inventory.getContainerSize(); slot++) {
            ItemStack stack = inventory.getItem(slot);
            // Stacked containers share their contents, so adding one item would add it to every one of them.
            if (stack.getCount() == 1) {
                IItemHandler contents = stack.getCapability(Capabilities.ItemHandler.ITEM);
                if (contents != null) {
                    found.add(new Container(contents));
                }
            }
        }
        NetworkLinks.of(player).storage().ifPresent(found::add);
        return found;
    }

    /** One carried item that stores others. */
    private record Container(IItemHandler contents) implements ItemStorage {
        @Override
        public ItemStack insert(ItemStack stack) {
            ItemStack left = stack.copy();
            for (int slot = 0; slot < contents.getSlots() && !left.isEmpty(); slot++) {
                if (ItemStack.isSameItemSameComponents(contents.getStackInSlot(slot), left)) {
                    left = contents.insertItem(slot, left, false);
                }
            }
            return left;
        }

        @Override
        public int extract(ItemStack wanted, int amount, boolean simulate) {
            int taken = 0;
            for (int slot = 0; slot < contents.getSlots() && taken < amount; slot++) {
                if (ItemStack.isSameItemSameComponents(contents.getStackInSlot(slot), wanted)) {
                    taken += contents.extractItem(slot, amount - taken, simulate).getCount();
                }
            }
            return taken;
        }

        @Override
        public Optional<FoundBlock> take(Item item) {
            for (int i = 0; i < contents.getSlots(); i++) {
                int slot = i;
                if (contents.getStackInSlot(slot).is(item)) {
                    ItemStack taken = contents.extractItem(slot, 1, false);
                    if (!taken.isEmpty()) {
                        return Optional.of(new FoundBlock(taken, unused -> contents.insertItem(slot, unused, false)));
                    }
                }
            }
            return Optional.empty();
        }

        @Override
        public long count(Item item) {
            long count = 0;
            for (int slot = 0; slot < contents.getSlots(); slot++) {
                ItemStack stack = contents.getStackInSlot(slot);
                count += stack.is(item) ? stack.getCount() : 0;
            }
            return count;
        }
    }
}
