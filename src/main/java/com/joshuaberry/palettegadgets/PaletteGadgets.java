package com.joshuaberry.palettegadgets;

import com.joshuaberry.palettegadgets.compat.Ae2Network;
import com.joshuaberry.palettegadgets.generator.GeneratorSwitch;
import com.joshuaberry.palettegadgets.item.GadgetRun;
import com.joshuaberry.palettegadgets.network.ModPayloads;
import com.joshuaberry.palettegadgets.placement.StoredBlocks;
import com.joshuaberry.palettegadgets.registry.ModBlocks;
import com.joshuaberry.palettegadgets.registry.ModCapabilities;
import com.joshuaberry.palettegadgets.registry.ModCreativeTabs;
import com.joshuaberry.palettegadgets.registry.ModDataComponents;
import com.joshuaberry.palettegadgets.registry.ModItems;
import com.joshuaberry.palettegadgets.undo.UndoHistory;

import net.minecraft.resources.ResourceLocation;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/**
 * The mod's entry point. NeoForge finds it through the {@code @Mod} annotation, whose value must match the mod id in
 * neoforge.mods.toml. It is loaded on clients and dedicated servers, so it must not use client-only classes; those
 * belong in {@code client.PaletteGadgetsClient}.
 */
@Mod(PaletteGadgets.MOD_ID)
public final class PaletteGadgets {
    public static final String MOD_ID = "palettegadgets";

    /** An id from before the mod was renamed. NeoForge can treat these as aliases, so old worlds still load. */
    public static ResourceLocation oldId(String name) {
        return ResourceLocation.fromNamespaceAndPath("builderstools", name);
    }

    // NeoForge passes in the mod event bus, which carries startup events such as registration. In-game events, such as
    // a block being placed, are on a different bus: NeoForge.EVENT_BUS.
    public PaletteGadgets(IEventBus modEventBus, ModContainer container) {
        container.registerConfig(ModConfig.Type.SERVER, Config.SPEC);
        container.registerConfig(ModConfig.Type.COMMON, GeneratorSwitch.SPEC);
        GeneratorSwitch.register(modEventBus);
        ModBlocks.register(modEventBus);
        ModDataComponents.COMPONENTS.register(modEventBus);
        ModItems.ITEMS.register(modEventBus);
        ModCreativeTabs.TABS.register(modEventBus);
        modEventBus.addListener(ModPayloads::register);
        modEventBus.addListener(ModCapabilities::register);
        // Mods are set up at the same time on several threads, so enqueueWork makes this wait for its turn.
        modEventBus.addListener((FMLCommonSetupEvent event) -> event.enqueueWork(() -> {
            if (ModList.get().isLoaded("ae2")) {
                Ae2Network.install();
            }
        }));

        NeoForge.EVENT_BUS.addListener((ServerTickEvent.Post event) -> {
            GadgetRun.tickAll();
            StoredBlocks.tick(event.getServer());
        });
        NeoForge.EVENT_BUS.addListener((PlayerEvent.PlayerLoggedOutEvent event) -> {
            GadgetRun.stop(event.getEntity());
            UndoHistory.forget(event.getEntity());
            StoredBlocks.forget(event.getEntity());
        });
        // In singleplayer the game keeps running after leaving a world, so clear everything for the next one.
        NeoForge.EVENT_BUS.addListener((ServerStoppedEvent event) -> {
            GadgetRun.stopAll();
            UndoHistory.clear();
            StoredBlocks.clear();
        });
    }
}
