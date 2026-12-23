package com.joshuaberry.builderstools;

import com.joshuaberry.builderstools.generator.GeneratorSwitch;
import com.joshuaberry.builderstools.item.ToolRun;
import com.joshuaberry.builderstools.network.ModPayloads;
import com.joshuaberry.builderstools.registry.ModBlocks;
import com.joshuaberry.builderstools.registry.ModCapabilities;
import com.joshuaberry.builderstools.registry.ModCreativeTabs;
import com.joshuaberry.builderstools.registry.ModDataComponents;
import com.joshuaberry.builderstools.registry.ModItems;
import com.joshuaberry.builderstools.undo.UndoHistory;

import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/**
 * The mod's entry point. NeoForge finds it through the {@code @Mod} annotation, whose value must match the mod id in
 * neoforge.mods.toml. It is loaded on clients and dedicated servers, so it must not use client-only classes; those
 * belong in {@code client.BuildersToolsClient}.
 */
@Mod(BuildersTools.MOD_ID)
public final class BuildersTools {
    public static final String MOD_ID = "builderstools";

    // NeoForge passes in the mod event bus, which carries startup events such as registration. In-game events, such as
    // a block being placed, are on a different bus: NeoForge.EVENT_BUS.
    public BuildersTools(IEventBus modEventBus, ModContainer container) {
        container.registerConfig(ModConfig.Type.SERVER, Config.SPEC);
        container.registerConfig(ModConfig.Type.COMMON, GeneratorSwitch.SPEC);
        GeneratorSwitch.register(modEventBus);
        ModBlocks.register(modEventBus);
        ModDataComponents.COMPONENTS.register(modEventBus);
        ModItems.ITEMS.register(modEventBus);
        ModCreativeTabs.TABS.register(modEventBus);
        modEventBus.addListener(ModPayloads::register);
        modEventBus.addListener(ModCapabilities::register);

        NeoForge.EVENT_BUS.addListener((ServerTickEvent.Post event) -> ToolRun.tickAll());
        NeoForge.EVENT_BUS.addListener((PlayerEvent.PlayerLoggedOutEvent event) -> {
            ToolRun.stop(event.getEntity());
            UndoHistory.forget(event.getEntity());
        });
        // In singleplayer the game keeps running after leaving a world, so clear everything for the next one.
        NeoForge.EVENT_BUS.addListener((ServerStoppedEvent event) -> {
            ToolRun.stopAll();
            UndoHistory.clear();
        });
    }
}
