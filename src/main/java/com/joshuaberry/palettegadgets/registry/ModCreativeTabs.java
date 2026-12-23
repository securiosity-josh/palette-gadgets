package com.joshuaberry.palettegadgets.registry;

import com.joshuaberry.palettegadgets.Config;
import com.joshuaberry.palettegadgets.PaletteGadgets;
import com.joshuaberry.palettegadgets.energy.GadgetEnergy;
import com.joshuaberry.palettegadgets.generator.GeneratorSwitch;
import com.joshuaberry.palettegadgets.item.PaletteGadgetItem;

import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/** The mod's own tab in the creative menu. */
public final class ModCreativeTabs {
    public static final DeferredRegister<CreativeModeTab> TABS =
            DeferredRegister.create(Registries.CREATIVE_MODE_TAB, PaletteGadgets.MOD_ID);

    public static final DeferredHolder<CreativeModeTab, CreativeModeTab> MAIN = TABS.register("main", () -> CreativeModeTab.builder()
            .title(Component.translatable("itemGroup.palettegadgets"))
            .icon(() -> ModItems.TEXTURISER_GADGET.toStack())
            // Lists every item the mod registers, so new tools show up here without further changes.
            .displayItems((parameters, output) -> ModItems.ITEMS.getEntries().forEach(item -> {
                if (item.get() == ModItems.COAL_GENERATOR.get() && !GeneratorSwitch.isEnabled()) {
                    return; // JEI goes by the creative tabs, so this hides it there too
                }
                output.accept(item.get());
                if (item.get() instanceof PaletteGadgetItem) { // also offer a fully charged one
                    ItemStack charged = new ItemStack(item.get());
                    GadgetEnergy.set(charged, Config.toolCapacity());
                    output.accept(charged);
                }
            }))
            .build());

    private ModCreativeTabs() {}
}
