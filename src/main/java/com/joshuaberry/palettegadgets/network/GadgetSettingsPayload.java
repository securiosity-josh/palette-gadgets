package com.joshuaberry.palettegadgets.network;

import com.joshuaberry.palettegadgets.PaletteGadgets;
import com.joshuaberry.palettegadgets.item.GadgetSettings;
import com.joshuaberry.palettegadgets.item.PaletteGadgetItem;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/**
 * Sent from client to server when the player changes something in the settings menu. The menu only exists on the
 * client, but items may only be changed on the server, so a message is needed. The server looks up the held tool
 * itself, because a modified client could send anything.
 */
public record GadgetSettingsPayload(GadgetSettings settings) implements CustomPacketPayload {
    public static final Type<GadgetSettingsPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(PaletteGadgets.MOD_ID, "tool_settings"));
    public static final StreamCodec<ByteBuf, GadgetSettingsPayload> STREAM_CODEC =
            GadgetSettings.STREAM_CODEC.map(GadgetSettingsPayload::new, GadgetSettingsPayload::settings);

    @Override
    public Type<GadgetSettingsPayload> type() {
        return TYPE;
    }

    static void handle(GadgetSettingsPayload payload, IPayloadContext context) {
        ItemStack tool = heldTool(context.player());
        if (!tool.isEmpty()) {
            PaletteGadgetItem.applySettings(context.player(), tool, payload.settings());
        }
    }

    /** The tool the player is holding, main hand first, or an empty stack. The client uses this too, so both agree. */
    public static ItemStack heldTool(Player player) {
        for (InteractionHand hand : InteractionHand.values()) {
            ItemStack stack = player.getItemInHand(hand);
            if (stack.getItem() instanceof PaletteGadgetItem) {
                return stack;
            }
        }
        return ItemStack.EMPTY;
    }
}
