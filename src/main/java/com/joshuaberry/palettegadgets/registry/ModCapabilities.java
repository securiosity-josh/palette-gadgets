package com.joshuaberry.palettegadgets.registry;

import com.joshuaberry.palettegadgets.energy.GadgetEnergy;

import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;

/** Tells NeoForge which of our things hold energy or items, so cables, chargers, hoppers and pipes work with them. */
public final class ModCapabilities {
    private ModCapabilities() {}

    public static void register(RegisterCapabilitiesEvent event) {
        event.registerItem(Capabilities.EnergyStorage.ITEM, (stack, context) -> GadgetEnergy.storage(stack),
                ModItems.TEXTURISER_GADGET, ModItems.RING_GADGET, ModItems.GRADIENT_GADGET, ModItems.POLAR_ARRAY_GADGET);
        event.registerBlockEntity(Capabilities.EnergyStorage.BLOCK, ModBlocks.COAL_GENERATOR_ENTITY.get(),
                (generator, side) -> generator.energy());
        event.registerBlockEntity(Capabilities.ItemHandler.BLOCK, ModBlocks.COAL_GENERATOR_ENTITY.get(),
                (generator, side) -> generator.fuelInput());
    }
}
