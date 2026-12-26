package com.joshuaberry.palettegadgets.energy;

import com.joshuaberry.palettegadgets.Config;
import com.joshuaberry.palettegadgets.registry.ModDataComponents;

import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.transfer.access.ItemAccess;
import net.neoforged.neoforge.transfer.energy.EnergyHandler;
import net.neoforged.neoforge.transfer.energy.ItemAccessEnergyHandler;

/** The FE stored in a tool, kept in a data component on the item. */
public final class GadgetEnergy {
    /** Most FE a tool accepts at once. */
    private static final int MAX_RECEIVE = 5_000;

    private GadgetEnergy() {}

    /**
     * What chargers, including those of other mods, see. It can be filled but not drained (the last argument), so
     * machines and cables can't pull power out of a tool.
     *
     * @param tool where the tool is, such as a slot. NeoForge uses this instead of the stack itself, so that it can put a changed
     *             copy back there
     */
    public static EnergyHandler storage(ItemAccess tool) {
        return new ItemAccessEnergyHandler(tool, ModDataComponents.ENERGY.get(), Config.toolCapacity(), MAX_RECEIVE, 0);
    }

    public static int get(ItemStack tool) {
        return Mth.clamp(tool.getOrDefault(ModDataComponents.ENERGY, 0), 0, Config.toolCapacity());
    }

    public static void set(ItemStack tool, int energy) {
        tool.set(ModDataComponents.ENERGY, Mth.clamp(energy, 0, Config.toolCapacity()));
    }
}
