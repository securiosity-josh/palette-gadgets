package com.joshuaberry.builderstools.client;

import org.lwjgl.glfw.GLFW;

import com.joshuaberry.builderstools.BuildersTools;
import com.joshuaberry.builderstools.item.PaletteToolItem;
import com.joshuaberry.builderstools.item.RingToolItem;
import com.joshuaberry.builderstools.item.ToolSettings;
import com.joshuaberry.builderstools.network.PickBlockPayload;
import com.joshuaberry.builderstools.network.ToolSettingsPayload;
import com.joshuaberry.builderstools.network.UndoPayload;
import com.joshuaberry.builderstools.palette.Clumping;
import com.joshuaberry.builderstools.registry.ModBlocks;
import com.joshuaberry.builderstools.registry.ModDataComponents;
import com.mojang.blaze3d.platform.InputConstants;

import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;
import net.neoforged.neoforge.client.event.RenderGuiEvent;
import net.neoforged.neoforge.client.settings.KeyConflictContext;
import net.neoforged.neoforge.client.settings.KeyModifier;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * Client-only entry point. {@code dist = Dist.CLIENT} means a dedicated server never loads this class, so it is the
 * place for anything that uses net.minecraft.client, such as key bindings, screens and rendering.
 */
@Mod(value = BuildersTools.MOD_ID, dist = Dist.CLIENT)
public final class BuildersToolsClient {
    // Alt + a key rather than a single key, because big modpacks already use nearly every single key. Players can change
    // them under Options > Controls. UNIVERSAL rather than IN_GAME, so the same key can also close the menu.
    static final KeyMapping OPEN_SETTINGS = altKey(PaletteToolItem.SETTINGS_KEY_NAME, GLFW.GLFW_KEY_V);
    private static final KeyMapping UNDO = altKey(PaletteToolItem.UNDO_KEY_NAME, GLFW.GLFW_KEY_Z);

    public BuildersToolsClient(IEventBus modEventBus) {
        modEventBus.addListener((RegisterKeyMappingsEvent event) -> {
            event.register(OPEN_SETTINGS);
            event.register(UNDO);
        });
        modEventBus.addListener((RegisterMenuScreensEvent event) ->
                event.register(ModBlocks.COAL_GENERATOR_MENU.get(), CoalGeneratorScreen::new));
        NeoForge.EVENT_BUS.addListener(BuildersToolsClient::onClientTick);
        NeoForge.EVENT_BUS.addListener(BuildersToolsClient::onScroll);
        NeoForge.EVENT_BUS.addListener(BuildersToolsClient::beforeClientTick);
        NeoForge.EVENT_BUS.addListener(TargetOutline::render);
        NeoForge.EVENT_BUS.addListener(ShapePreview::render);
        NeoForge.EVENT_BUS.addListener(ShapePreview::renderText);
        // Hide the hotbar, hearts and so on behind the settings menu, which needs the space.
        NeoForge.EVENT_BUS.addListener((RenderGuiEvent.Pre event) -> {
            if (Minecraft.getInstance().screen instanceof ToolSettingsScreen) {
                event.setCanceled(true);
            }
        });
        NeoForge.EVENT_BUS.addListener(SwapAnimation::render);
    }

    private static KeyMapping altKey(String name, int key) {
        return new KeyMapping(name, KeyConflictContext.UNIVERSAL, KeyModifier.ALT,
                InputConstants.Type.KEYSYM, key, "key.categories.builderstools");
    }

    /** Sneak + scroll changes the clumping. Only fires in the game itself, not in menus. */
    private static void onScroll(InputEvent.MouseScrollingEvent event) {
        LocalPlayer player = Minecraft.getInstance().player;
        // Only the main hand: with the tool in the off hand, scrolling should still switch the item in the main one.
        if (player == null || player.isSpectator() || !player.isShiftKeyDown()
                || !(player.getMainHandItem().getItem() instanceof PaletteToolItem) || event.getScrollDeltaY() == 0) {
            return;
        }
        event.setCanceled(true); // don't also switch hotbar slots
        ItemStack tool = player.getMainHandItem();
        ToolSettings settings = ToolSettings.of(tool);
        Clumping clumping = settings.clumping().step(event.getScrollDeltaY() > 0 ? 1 : -1);
        // Change our own copy too, so scrolling several steps quickly doesn't have to wait for the server's answer.
        tool.set(ModDataComponents.CLUMPING, clumping);
        PacketDistributor.sendToServer(new ToolSettingsPayload(settings.withClumping(clumping)));
        player.displayClientMessage(Component.translatable(settings.random()
                ? "tooltip.builderstools.clumping"
                : "message.builderstools.clumping.needs_random", clumping.displayName()), true);
    }

    /**
     * Sneak + pick block (middle-click) picks a block for the Ring Tool. Checked before Minecraft handles its own keys, so
     * it doesn't also switch to that block in the hotbar. Its own version doesn't work at a distance either.
     */
    private static void beforeClientTick(ClientTickEvent.Pre event) {
        Minecraft minecraft = Minecraft.getInstance();
        LocalPlayer player = minecraft.player;
        if (player == null || minecraft.screen != null || player.isSpectator() || !player.isShiftKeyDown()
                || !(player.getMainHandItem().getItem() instanceof RingToolItem)) {
            return;
        }
        while (minecraft.options.keyPickItem.consumeClick()) {
            PacketDistributor.sendToServer(new PickBlockPayload());
        }
    }

    private static void onClientTick(ClientTickEvent.Post event) {
        Minecraft minecraft = Minecraft.getInstance();
        TargetOutline.tick(minecraft.player);
        ShapePreview.tick(minecraft.player);
        SwapAnimation.tick();
        while (UNDO.consumeClick()) {
            if (minecraft.player != null && minecraft.screen == null && !ToolSettingsPayload.heldTool(minecraft.player).isEmpty()) {
                PacketDistributor.sendToServer(new UndoPayload());
            }
        }
        // consumeClick returns true once for each press since the last check.
        while (OPEN_SETTINGS.consumeClick()) {
            if (minecraft.player != null && minecraft.screen == null) {
                ItemStack tool = ToolSettingsPayload.heldTool(minecraft.player);
                if (!tool.isEmpty()) {
                    minecraft.setScreen(new ToolSettingsScreen(tool));
                }
            }
        }
    }
}
