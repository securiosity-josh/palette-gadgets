package com.joshuaberry.palettegadgets.generator;

import java.util.function.Supplier;

import com.joshuaberry.palettegadgets.PaletteGadgets;

import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.block.entity.FuelValues;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.transfer.access.ItemAccess;
import net.neoforged.neoforge.transfer.item.ItemResource;
import net.neoforged.neoforge.transfer.item.ItemStacksResourceHandler;

/** The generator's two slots and what fits in them. */
class GeneratorItems extends ItemStacksResourceHandler {
    static final int FUEL = 0;
    static final int CHARGE = 1;

    /** Listed in data/palettegadgets/tags/item/generator_fuel.json, so modpacks can add to it. */
    private static final TagKey<Item> FUEL_TAG = TagKey.create(Registries.ITEM,
            Identifier.fromNamespaceAndPath(PaletteGadgets.MOD_ID, "generator_fuel"));

    private final Supplier<FuelValues> fuelValues;

    /** @param fuelValues how long everything burns, which the level knows. Not asked for until it is needed */
    GeneratorItems(Supplier<FuelValues> fuelValues) {
        super(2);
        this.fuelValues = fuelValues;
    }

    @Override
    public boolean isValid(int slot, ItemResource item) {
        if (slot == FUEL) {
            return item.is(FUEL_TAG) && burnTicks(item) > 0;
        }
        // NeoForge: a capability is a feature one mod can offer and another can look up. Asking for energy storage
        // means any mod's chargeable item works here, not just ours.
        return ItemAccess.forStack(item.toStack()).getCapability(Capabilities.Energy.ITEM) != null;
    }

    int burnTicks(ItemResource item) {
        return item.toStack().getBurnTime(RecipeType.SMELTING, fuelValues.get());
    }
}
