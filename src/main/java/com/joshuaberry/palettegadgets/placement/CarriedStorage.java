package com.joshuaberry.palettegadgets.placement;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.transfer.ResourceHandler;
import net.neoforged.neoforge.transfer.access.ItemAccess;
import net.neoforged.neoforge.transfer.item.ItemResource;
import net.neoforged.neoforge.transfer.transaction.Transaction;

/**
 * All the storage a player can reach with a gadget: first the items they carry that store other items, such as backpacks and pocket
 * storage, and then the network the gadget is linked to. Server only.
 *
 * <p>The carried ones are found through a capability, NeoForge's way for mods to offer something without knowing each other: any
 * item that provides {@link Capabilities.Item#ITEM} can be filled and emptied, whichever mod it is from.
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
                ResourceHandler<ItemResource> contents = ItemAccess.forPlayerSlot(player, slot).getCapability(Capabilities.Item.ITEM);
                if (contents != null) {
                    found.add(new Container(contents));
                }
            }
        }
        NetworkLinks.of(player).storage().ifPresent(found::add);
        return found;
    }

    /**
     * One carried item that stores others.
     *
     * <p>NeoForge moves items in transactions: changes only become final with {@link Transaction#commit}. If a transaction is
     * closed without that, everything done in it is taken back, which also makes for an easy way to ask what would happen.
     */
    private record Container(ResourceHandler<ItemResource> contents) implements ItemStorage {
        @Override
        public ItemStack insert(ItemStack stack) {
            ItemResource resource = ItemResource.of(stack);
            int left = stack.getCount();
            try (Transaction transaction = Transaction.openRoot()) {
                for (int slot = 0; slot < contents.size() && left > 0; slot++) {
                    if (contents.getResource(slot).equals(resource)) {
                        left -= contents.insert(slot, resource, left, transaction);
                    }
                }
                transaction.commit();
            }
            return stack.copyWithCount(left);
        }

        @Override
        public int extract(ItemStack wanted, int amount, boolean simulate) {
            if (wanted.isEmpty() || amount <= 0) {
                return 0;
            }
            try (Transaction transaction = Transaction.openRoot()) {
                int taken = contents.extract(ItemResource.of(wanted), amount, transaction);
                if (!simulate) {
                    transaction.commit();
                }
                return taken;
            }
        }

        @Override
        public Optional<FoundBlock> take(Item item) {
            for (int i = 0; i < contents.size(); i++) {
                int slot = i;
                ItemResource resource = contents.getResource(slot);
                if (resource.is(item)) {
                    try (Transaction transaction = Transaction.openRoot()) {
                        if (contents.extract(slot, resource, 1, transaction) == 1) {
                            transaction.commit();
                            return Optional.of(new FoundBlock(resource.toStack(), unused -> putBack(slot, unused)));
                        }
                    }
                }
            }
            return Optional.empty();
        }

        private ItemStack putBack(int slot, ItemStack stack) {
            try (Transaction transaction = Transaction.openRoot()) {
                ItemResource resource = ItemResource.of(stack);
                int added = contents.insert(slot, resource, stack.getCount(), transaction);
                if (added < stack.getCount()) { // a bundle moves its other items up when one runs out
                    added += contents.insert(resource, stack.getCount() - added, transaction);
                }
                transaction.commit();
                return stack.copyWithCount(stack.getCount() - added);
            }
        }

        @Override
        public long count(Item item) {
            long count = 0;
            for (int slot = 0; slot < contents.size(); slot++) {
                count += contents.getResource(slot).is(item) ? contents.getAmountAsLong(slot) : 0;
            }
            return count;
        }
    }
}
