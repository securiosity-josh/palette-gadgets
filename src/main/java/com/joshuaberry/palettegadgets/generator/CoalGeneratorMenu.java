package com.joshuaberry.palettegadgets.generator;

import com.joshuaberry.palettegadgets.registry.ModBlocks;

import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.SimpleContainerData;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.transfer.item.ResourceHandlerSlot;

/**
 * The generator's slots and numbers. One copy runs on the server with the real contents, and one on the client that
 * Minecraft keeps in sync. How it looks is in the client-only CoalGeneratorScreen.
 */
public class CoalGeneratorMenu extends AbstractContainerMenu {
    static final int BURN_LEFT = 0;
    static final int BURN_TOTAL = 1;
    static final int ENERGY_LOW = 2;
    static final int ENERGY_HIGH = 3;
    static final int DATA_COUNT = 4;

    /** The generator's own slots come first; the player's 36 slots follow. */
    private static final int OWN_SLOTS = 2;

    private final ContainerData data;
    private final ContainerLevelAccess access;

    /** Used on the client, which starts with empty stand-ins until the server sends the contents. */
    public CoalGeneratorMenu(int id, Inventory inventory) {
        this(id, inventory, new GeneratorItems(() -> inventory.player.level().fuelValues()), new SimpleContainerData(DATA_COUNT), ContainerLevelAccess.NULL);
    }

    CoalGeneratorMenu(int id, Inventory inventory, GeneratorItems items, ContainerData data, ContainerLevelAccess access) {
        super(ModBlocks.COAL_GENERATOR_MENU.get(), id);
        this.data = data;
        this.access = access;

        addSlot(new ResourceHandlerSlot(items, items::set, GeneratorItems.FUEL, 44, 44));
        addSlot(new ResourceHandlerSlot(items, items::set, GeneratorItems.CHARGE, 98, 44));
        for (int row = 0; row < 3; row++) {
            for (int column = 0; column < 9; column++) {
                addSlot(new Slot(inventory, 9 + row * 9 + column, 8 + column * 18, 84 + row * 18));
            }
        }
        for (int column = 0; column < 9; column++) {
            addSlot(new Slot(inventory, column, 8 + column * 18, 142));
        }
        addDataSlots(data);
    }

    /** How much of the current piece of fuel is left, from 0 to 1. */
    public float burnProgress() {
        int total = data.get(BURN_TOTAL) & 0xFFFF;
        return total == 0 ? 0 : (float) (data.get(BURN_LEFT) & 0xFFFF) / total;
    }

    public int energy() {
        // The client receives signed 16-bit numbers, so mask off the sign before joining the halves.
        return (data.get(ENERGY_HIGH) & 0xFFFF) << 16 | data.get(ENERGY_LOW) & 0xFFFF;
    }

    /** Shift-click. */
    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        Slot slot = slots.get(index);
        if (!slot.hasItem()) {
            return ItemStack.EMPTY;
        }
        ItemStack stack = slot.getItem();
        ItemStack before = stack.copy();
        // From the generator to the player, or the other way. Slots refuse items that don't belong in them.
        boolean moved = index < OWN_SLOTS
                ? moveItemStackTo(stack, OWN_SLOTS, slots.size(), true)
                : moveItemStackTo(stack, 0, OWN_SLOTS, false);
        if (!moved) {
            return ItemStack.EMPTY;
        }
        if (stack.isEmpty()) {
            slot.setByPlayer(ItemStack.EMPTY);
        } else {
            slot.setChanged();
        }
        slot.onTake(player, stack);
        return before;
    }

    /** Closes the menu when the block is gone or the player walks away. */
    @Override
    public boolean stillValid(Player player) {
        return stillValid(access, player, ModBlocks.COAL_GENERATOR.get());
    }
}
