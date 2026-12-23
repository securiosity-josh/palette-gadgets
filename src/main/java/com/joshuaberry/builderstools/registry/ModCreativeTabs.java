package com.joshuaberry.builderstools.registry;

import com.joshuaberry.builderstools.BuildersTools;
import com.joshuaberry.builderstools.Config;
import com.joshuaberry.builderstools.energy.ToolEnergy;
import com.joshuaberry.builderstools.generator.GeneratorSwitch;
import com.joshuaberry.builderstools.item.PaletteToolItem;

import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/** The mod's own tab in the creative menu. */
public final class ModCreativeTabs {
    public static final DeferredRegister<CreativeModeTab> TABS =
            DeferredRegister.create(Registries.CREATIVE_MODE_TAB, BuildersTools.MOD_ID);

    public static final DeferredHolder<CreativeModeTab, CreativeModeTab> MAIN = TABS.register("main", () -> CreativeModeTab.builder()
            .title(Component.translatable("itemGroup.builderstools"))
            .icon(() -> ModItems.TEXTURISER.toStack())
            // Lists every item the mod registers, so new tools show up here without further changes.
            .displayItems((parameters, output) -> ModItems.ITEMS.getEntries().forEach(item -> {
                if (item.get() == ModItems.COAL_GENERATOR.get() && !GeneratorSwitch.isEnabled()) {
                    return; // JEI goes by the creative tabs, so this hides it there too
                }
                output.accept(item.get());
                if (item.get() instanceof PaletteToolItem) { // also offer a fully charged one
                    ItemStack charged = new ItemStack(item.get());
                    ToolEnergy.set(charged, Config.toolCapacity());
                    output.accept(charged);
                }
            }))
            .build());

    private ModCreativeTabs() {}
}
