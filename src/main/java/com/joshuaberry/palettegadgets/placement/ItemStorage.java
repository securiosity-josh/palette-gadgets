package com.joshuaberry.palettegadgets.placement;

import java.util.Optional;

import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/** Something outside the player's inventory that gadgets can take blocks from and put them in. Server only. */
public interface ItemStorage {
    /**
     * Adds to items like this that are already there. Never starts a new entry, so nothing fills up with things the player
     * didn't choose to keep there.
     *
     * @return what didn't fit, or all of it if there are none yet
     */
    ItemStack insert(ItemStack stack);

    /**
     * Takes out up to this many of the item.
     *
     * @param simulate true to only find out how many could be taken
     * @return how many were taken
     */
    int extract(ItemStack wanted, int amount, boolean simulate);

    /** Takes out one of an item, whatever its other properties, such as a custom name. */
    Optional<FoundBlock> take(Item item);

    /** How many there are of an item, whatever their other properties. */
    long count(Item item);
}
