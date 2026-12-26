package com.joshuaberry.palettegadgets.placement;

import java.util.Optional;
import java.util.function.UnaryOperator;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/**
 * A stack to place from. One from the inventory is the real stack, so using it up is all there is to it. One from storage has
 * been taken out, so call {@link #putBack} afterwards in case it wasn't used.
 *
 * @param storage puts blocks back where this one was taken from and returns what doesn't fit. Null if it is in the inventory
 */
public record FoundBlock(ItemStack stack, UnaryOperator<ItemStack> storage) {
    public static FoundBlock inInventory(ItemStack stack) {
        return new FoundBlock(stack, null);
    }

    /** Looks in the main inventory, then in storage, and last in the hotbar, so that stays as it is. Server only. */
    public static Optional<FoundBlock> anywhere(Player player, Identifier block) {
        Optional<Item> item = itemOf(block);
        if (item.isEmpty()) {
            return Optional.empty();
        }
        if (player.hasInfiniteMaterials()) { // nothing is used up, so there is no need to be carrying one
            return Optional.of(inInventory(new ItemStack(item.get())));
        }
        Inventory inventory = player.getInventory();
        return find(inventory, item.get(), Inventory.getSelectionSize(), inventory.getNonEquipmentItems().size())
                .or(() -> CarriedStorage.take(player, item.get()))
                .or(() -> find(inventory, item.get(), 0, Inventory.getSelectionSize()));
    }

    /** Whether {@link #anywhere} would find something. Works on both sides and changes nothing. */
    public static boolean isAvailable(Player player, Identifier block) {
        return itemOf(block).isPresent() && (player.hasInfiniteMaterials() || count(player, block) > 0);
    }

    /** How many the player has, including in carried storage. Works on both sides. */
    public static int count(Player player, Identifier block) {
        return itemOf(block).map(item -> player.getInventory().getNonEquipmentItems().stream()
                .filter(stack -> stack.is(item)).mapToInt(ItemStack::getCount).sum() + StoredBlocks.count(player, block)).orElse(0);
    }

    /** Returns what is left of a stack from storage. */
    public void putBack(Player player) {
        if (storage != null && !stack.isEmpty()) {
            give(player, storage.apply(stack.copy()));
        }
    }

    private static void give(Player player, ItemStack stack) {
        if (!stack.isEmpty() && !player.getInventory().add(stack)) {
            player.drop(stack, false);
        }
    }

    /** Empty if its mod was removed. */
    private static Optional<Item> itemOf(Identifier block) {
        return BuiltInRegistries.ITEM.getOptional(block).filter(BlockItem.class::isInstance);
    }

    private static Optional<FoundBlock> find(Inventory inventory, Item item, int firstSlot, int endSlot) {
        for (int slot = firstSlot; slot < endSlot; slot++) {
            if (inventory.getNonEquipmentItems().get(slot).is(item)) {
                return Optional.of(inInventory(inventory.getNonEquipmentItems().get(slot)));
            }
        }
        return Optional.empty();
    }
}
