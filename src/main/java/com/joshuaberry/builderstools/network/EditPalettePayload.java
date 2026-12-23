package com.joshuaberry.builderstools.network;

import com.joshuaberry.builderstools.BuildersTools;
import com.joshuaberry.builderstools.item.PaletteToolItem;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/**
 * Sent from client to server to save the hotbar as a palette on the held tool, or to delete a saved one.
 *
 * @param save true to save, false to delete
 */
public record EditPalettePayload(String name, boolean save) implements CustomPacketPayload {
    public static final Type<EditPalettePayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(BuildersTools.MOD_ID, "edit_palette"));
    public static final StreamCodec<ByteBuf, EditPalettePayload> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.stringUtf8(64), EditPalettePayload::name,
            ByteBufCodecs.BOOL, EditPalettePayload::save,
            EditPalettePayload::new);

    @Override
    public Type<EditPalettePayload> type() {
        return TYPE;
    }

    static void handle(EditPalettePayload payload, IPayloadContext context) {
        ItemStack tool = ToolSettingsPayload.heldTool(context.player());
        if (tool.isEmpty()) {
            return;
        }
        if (payload.save()) {
            PaletteToolItem.savePalette(context.player(), tool, payload.name());
        } else {
            PaletteToolItem.deletePalette(tool, payload.name());
        }
    }
}
