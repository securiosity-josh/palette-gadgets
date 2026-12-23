package com.joshuaberry.builderstools.registry;

import com.joshuaberry.builderstools.energy.ToolEnergy;

import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;

/** Tells NeoForge which of our things hold energy or items, so cables, chargers, hoppers and pipes work with them. */
public final class ModCapabilities {
    private ModCapabilities() {}

    public static void register(RegisterCapabilitiesEvent event) {
        event.registerItem(Capabilities.EnergyStorage.ITEM, (stack, context) -> ToolEnergy.storage(stack),
                ModItems.TEXTURISER, ModItems.BUILDING_TOOL, ModItems.RING_TOOL, ModItems.GRADIENT_TOOL);
        event.registerBlockEntity(Capabilities.EnergyStorage.BLOCK, ModBlocks.COAL_GENERATOR_ENTITY.get(),
                (generator, side) -> generator.energy());
        event.registerBlockEntity(Capabilities.ItemHandler.BLOCK, ModBlocks.COAL_GENERATOR_ENTITY.get(),
                (generator, side) -> generator.fuelInput());
    }
}
