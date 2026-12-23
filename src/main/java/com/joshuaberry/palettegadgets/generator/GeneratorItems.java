package com.joshuaberry.palettegadgets.generator;

import com.joshuaberry.palettegadgets.PaletteGadgets;

import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeType;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.energy.IEnergyStorage;
import net.neoforged.neoforge.items.ItemStackHandler;

/** The generator's two slots and what fits in them. */
class GeneratorItems extends ItemStackHandler {
    static final int FUEL = 0;
    static final int CHARGE = 1;

    /** Listed in data/palettegadgets/tags/item/generator_fuel.json, so modpacks can add to it. */
    private static final TagKey<Item> FUEL_TAG = TagKey.create(Registries.ITEM,
            ResourceLocation.fromNamespaceAndPath(PaletteGadgets.MOD_ID, "generator_fuel"));

    GeneratorItems() {
        super(2);
    }

    @Override
    public boolean isItemValid(int slot, ItemStack stack) {
        if (slot == FUEL) {
            return stack.is(FUEL_TAG) && burnTicks(stack) > 0;
        }
        // NeoForge: a capability is a feature one mod can offer and another can look up. Asking for energy storage
        // means any mod's chargeable item works here, not just ours.
        IEnergyStorage energy = stack.getCapability(Capabilities.EnergyStorage.ITEM);
        return energy != null && energy.canReceive();
    }

    static int burnTicks(ItemStack stack) {
        return stack.getBurnTime(RecipeType.SMELTING);
    }
}
