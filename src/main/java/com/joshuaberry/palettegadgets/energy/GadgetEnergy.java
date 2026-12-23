package com.joshuaberry.palettegadgets.energy;

import com.joshuaberry.palettegadgets.Config;
import com.joshuaberry.palettegadgets.registry.ModDataComponents;

import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.energy.ComponentEnergyStorage;
import net.neoforged.neoforge.energy.IEnergyStorage;

/** The FE stored in a tool, kept in a data component on the item. */
public final class GadgetEnergy {
    /** Most FE a tool accepts at once. */
    private static final int MAX_RECEIVE = 5_000;

    private GadgetEnergy() {}

    /**
     * What chargers, including those of other mods, see. It can be filled but not drained (the last argument), so
     * machines and cables can't pull power out of a tool.
     */
    public static IEnergyStorage storage(ItemStack tool) {
        return new ComponentEnergyStorage(tool, ModDataComponents.ENERGY.get(), Config.toolCapacity(), MAX_RECEIVE, 0);
    }

    public static int get(ItemStack tool) {
        return Mth.clamp(tool.getOrDefault(ModDataComponents.ENERGY, 0), 0, Config.toolCapacity());
    }

    public static void set(ItemStack tool, int energy) {
        tool.set(ModDataComponents.ENERGY, Mth.clamp(energy, 0, Config.toolCapacity()));
    }
}
