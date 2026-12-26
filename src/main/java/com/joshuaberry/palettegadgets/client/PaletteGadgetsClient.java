package com.joshuaberry.palettegadgets.client;

import org.lwjgl.glfw.GLFW;

import com.joshuaberry.palettegadgets.PaletteGadgets;
import com.joshuaberry.palettegadgets.item.GadgetSettings;
import com.joshuaberry.palettegadgets.item.PaletteGadgetItem;
import com.joshuaberry.palettegadgets.item.RingGadgetItem;
import com.joshuaberry.palettegadgets.network.GadgetSettingsPayload;
import com.joshuaberry.palettegadgets.network.PickBlockPayload;
import com.joshuaberry.palettegadgets.network.UndoPayload;
import com.joshuaberry.palettegadgets.palette.Clumping;
import com.joshuaberry.palettegadgets.registry.ModBlocks;
import com.joshuaberry.palettegadgets.registry.ModDataComponents;
import com.mojang.blaze3d.platform.InputConstants;

import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;
import net.neoforged.neoforge.client.event.RenderGuiEvent;
import net.neoforged.neoforge.client.settings.KeyConflictContext;
import net.neoforged.neoforge.client.settings.KeyModifier;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;

/**
 * Client-only entry point. {@code dist = Dist.CLIENT} means a dedicated server never loads this class, so it is the
 * place for anything that uses net.minecraft.client, such as key bindings, screens and rendering.
 */
@Mod(value = PaletteGadgets.MOD_ID, dist = Dist.CLIENT)
public final class PaletteGadgetsClient {
    /** The heading above our keys in the controls menu. */
    private static final KeyMapping.Category KEYS =
            new KeyMapping.Category(Identifier.fromNamespaceAndPath(PaletteGadgets.MOD_ID, "gadgets"));
    // Alt + a key rather than a single key, because big modpacks already use nearly every single key. Players can change
    // them under Options > Controls. UNIVERSAL rather than IN_GAME, so the same key can also close the menu.
    static final KeyMapping OPEN_SETTINGS = altKey(PaletteGadgetItem.SETTINGS_KEY_NAME, GLFW.GLFW_KEY_V);
    private static final KeyMapping UNDO = altKey(PaletteGadgetItem.UNDO_KEY_NAME, GLFW.GLFW_KEY_Z);

    public PaletteGadgetsClient(IEventBus modEventBus, ModContainer container) {
        container.registerConfig(ModConfig.Type.CLIENT, ClientConfig.SPEC);
        modEventBus.addListener((RegisterKeyMappingsEvent event) -> {
            event.registerCategory(KEYS);
            event.register(OPEN_SETTINGS);
            event.register(UNDO);
        });
        modEventBus.addListener((RegisterMenuScreensEvent event) ->
                event.register(ModBlocks.COAL_GENERATOR_MENU.get(), CoalGeneratorScreen::new));
        modEventBus.addListener(GhostBlocks::registerPipelines);
        NeoForge.EVENT_BUS.addListener(PaletteGadgetsClient::onClientTick);
        NeoForge.EVENT_BUS.addListener(PaletteGadgetsClient::onScroll);
        NeoForge.EVENT_BUS.addListener(PaletteGadgetsClient::beforeClientTick);
        NeoForge.EVENT_BUS.addListener(GhostBlocks::render); // before the outlines, so those are drawn on top
        NeoForge.EVENT_BUS.addListener(TargetOutline::render);
        NeoForge.EVENT_BUS.addListener(ShapePreview::render);
        NeoForge.EVENT_BUS.addListener(ShapePreview::renderText);
        // Hide the hotbar, hearts and so on behind the settings menu, which needs the space.
        NeoForge.EVENT_BUS.addListener((RenderGuiEvent.Pre event) -> {
            if (Minecraft.getInstance().screen instanceof GadgetSettingsScreen) {
                event.setCanceled(true);
            }
        });
        NeoForge.EVENT_BUS.addListener(SwapAnimation::render);
    }

    private static KeyMapping altKey(String name, int key) {
        return new KeyMapping(name, KeyConflictContext.UNIVERSAL, KeyModifier.ALT,
                InputConstants.Type.KEYSYM, key, KEYS);
    }

    /** Sneak + scroll changes the clumping. Only fires in the game itself, not in menus. */
    private static void onScroll(InputEvent.MouseScrollingEvent event) {
        LocalPlayer player = Minecraft.getInstance().player;
        // Only the main hand: with the tool in the off hand, scrolling should still switch the item in the main one.
        if (player == null || player.isSpectator() || !player.isShiftKeyDown()
                || !(player.getMainHandItem().getItem() instanceof PaletteGadgetItem) || event.getScrollDeltaY() == 0) {
            return;
        }
        event.setCanceled(true); // don't also switch hotbar slots
        ItemStack tool = player.getMainHandItem();
        GadgetSettings settings = GadgetSettings.of(tool);
        Clumping clumping = settings.clumping().step(event.getScrollDeltaY() > 0 ? 1 : -1);
        // Change our own copy too, so scrolling several steps quickly doesn't have to wait for the server's answer.
        tool.set(ModDataComponents.CLUMPING, clumping);
        ClientPacketDistributor.sendToServer(new GadgetSettingsPayload(settings.withClumping(clumping)));
        player.sendOverlayMessage(Component.translatable(settings.random()
                ? "tooltip.palettegadgets.clumping"
                : "message.palettegadgets.clumping.needs_random", clumping.displayName()));
    }

    /**
     * Sneak + pick block (middle-click) picks a block for the Ring Gadget. Checked before Minecraft handles its own keys, so
     * it doesn't also switch to that block in the hotbar. Its own version doesn't work at a distance either.
     */
    private static void beforeClientTick(ClientTickEvent.Pre event) {
        Minecraft minecraft = Minecraft.getInstance();
        LocalPlayer player = minecraft.player;
        if (player == null || minecraft.screen != null || player.isSpectator() || !player.isShiftKeyDown()
                || !(player.getMainHandItem().getItem() instanceof RingGadgetItem)) {
            return;
        }
        while (minecraft.options.keyPickItem.consumeClick()) {
            ClientPacketDistributor.sendToServer(new PickBlockPayload());
        }
    }

    private static void onClientTick(ClientTickEvent.Post event) {
        Minecraft minecraft = Minecraft.getInstance();
        TargetOutline.tick(minecraft.player);
        ShapePreview.tick(minecraft.player);
        GhostBlocks.tick(minecraft.player);
        SwapAnimation.tick();
        while (UNDO.consumeClick()) {
            if (minecraft.player != null && minecraft.screen == null && !GadgetSettingsPayload.heldTool(minecraft.player).isEmpty()) {
                ClientPacketDistributor.sendToServer(new UndoPayload());
            }
        }
        // consumeClick returns true once for each press since the last check.
        while (OPEN_SETTINGS.consumeClick()) {
            if (minecraft.player != null && minecraft.screen == null) {
                ItemStack tool = GadgetSettingsPayload.heldTool(minecraft.player);
                if (!tool.isEmpty()) {
                    minecraft.setScreen(new GadgetSettingsScreen(tool));
                }
            }
        }
    }
}
