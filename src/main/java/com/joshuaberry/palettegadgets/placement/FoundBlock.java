package com.joshuaberry.palettegadgets.placement;

import java.util.Optional;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.items.IItemHandler;

/**
 * A stack to place from. One from the inventory is the real stack, so using it up is all there is to it. One from storage has
 * been taken out, so call {@link #putBack} afterwards in case it wasn't used.
 *
 * @param storage where it was taken from, or null if it is in the inventory
 * @param slot    the slot of the storage
 */
public record FoundBlock(ItemStack stack, IItemHandler storage, int slot) {
    public static FoundBlock inInventory(ItemStack stack) {
        return new FoundBlock(stack, null, 0);
    }

    /** Looks in the main inventory, then in carried storage, and last in the hotbar, so that stays as it is. Server only. */
    public static Optional<FoundBlock> anywhere(Player player, ResourceLocation block) {
        Optional<Item> item = itemOf(block);
        if (item.isEmpty()) {
            return Optional.empty();
        }
        if (player.hasInfiniteMaterials()) { // nothing is used up, so there is no need to be carrying one
            return Optional.of(inInventory(new ItemStack(item.get())));
        }
        Inventory inventory = player.getInventory();
        return find(inventory, item.get(), Inventory.getSelectionSize(), inventory.items.size())
                .or(() -> CarriedStorage.take(player, item.get()))
                .or(() -> find(inventory, item.get(), 0, Inventory.getSelectionSize()));
    }

    /** @param fromStorage whether any of the items came out of storage */
    public record Payment(ItemStack items, boolean fromStorage) {}

    /** Uses up this many of a block. The caller has to check that there are enough, with {@link #count}. */
    public static Payment take(Player player, ResourceLocation block, int amount) {
        ItemStack taken = ItemStack.EMPTY;
        boolean fromStorage = false;
        for (int i = 0; i < amount; i++) {
            Optional<FoundBlock> found = anywhere(player, block);
            if (found.isEmpty()) {
                break;
            }
            if (taken.isEmpty()) {
                taken = found.get().stack.copyWithCount(1);
            } else {
                taken.grow(1);
            }
            found.get().stack.shrink(1);
            fromStorage |= found.get().storage != null;
        }
        return new Payment(taken, fromStorage);
    }

    /** Whether {@link #anywhere} would find something. Works on both sides and changes nothing. */
    public static boolean isAvailable(Player player, ResourceLocation block) {
        return itemOf(block).isPresent() && (player.hasInfiniteMaterials() || count(player, block) > 0);
    }

    /** How many the player has, including in carried storage. Works on both sides. */
    public static int count(Player player, ResourceLocation block) {
        return itemOf(block).map(item -> player.getInventory().items.stream()
                .filter(stack -> stack.is(item)).mapToInt(ItemStack::getCount).sum() + StoredBlocks.count(player, block)).orElse(0);
    }

    /** Returns what is left of a stack from storage. */
    public void putBack(Player player) {
        if (storage != null && !stack.isEmpty()) {
            ItemStack left = storage.insertItem(slot, stack.copy(), false);
            if (!left.isEmpty() && !player.getInventory().add(left)) {
                player.drop(left, false);
            }
        }
    }

    /** Empty if its mod was removed. */
    private static Optional<Item> itemOf(ResourceLocation block) {
        return BuiltInRegistries.ITEM.getOptional(block).filter(BlockItem.class::isInstance);
    }

    private static Optional<FoundBlock> find(Inventory inventory, Item item, int firstSlot, int endSlot) {
        for (int slot = firstSlot; slot < endSlot; slot++) {
            if (inventory.items.get(slot).is(item)) {
                return Optional.of(inInventory(inventory.items.get(slot)));
            }
        }
        return Optional.empty();
    }
}
