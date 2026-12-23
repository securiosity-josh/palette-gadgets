package com.joshuaberry.builderstools.network;

import com.joshuaberry.builderstools.BuildersTools;
import com.joshuaberry.builderstools.item.PaletteToolItem;
import com.joshuaberry.builderstools.item.ToolSettings;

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
public record ToolSettingsPayload(ToolSettings settings) implements CustomPacketPayload {
    public static final Type<ToolSettingsPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(BuildersTools.MOD_ID, "tool_settings"));
    public static final StreamCodec<ByteBuf, ToolSettingsPayload> STREAM_CODEC =
            ToolSettings.STREAM_CODEC.map(ToolSettingsPayload::new, ToolSettingsPayload::settings);

    @Override
    public Type<ToolSettingsPayload> type() {
        return TYPE;
    }

    static void handle(ToolSettingsPayload payload, IPayloadContext context) {
        ItemStack tool = heldTool(context.player());
        if (!tool.isEmpty()) {
            PaletteToolItem.applySettings(context.player(), tool, payload.settings());
        }
    }

    /** The tool the player is holding, main hand first, or an empty stack. The client uses this too, so both agree. */
    public static ItemStack heldTool(Player player) {
        for (InteractionHand hand : InteractionHand.values()) {
            ItemStack stack = player.getItemInHand(hand);
            if (stack.getItem() instanceof PaletteToolItem) {
                return stack;
            }
        }
        return ItemStack.EMPTY;
    }
}
