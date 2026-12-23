package com.joshuaberry.palettegadgets.network;

import com.joshuaberry.palettegadgets.PaletteGadgets;
import com.joshuaberry.palettegadgets.undo.UndoHistory;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/** Sent from client to server to undo the player's last click. The server keeps the history, so this carries no data. */
public record UndoPayload() implements CustomPacketPayload {
    public static final Type<UndoPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(PaletteGadgets.MOD_ID, "undo"));
    public static final StreamCodec<ByteBuf, UndoPayload> STREAM_CODEC = StreamCodec.unit(new UndoPayload());

    @Override
    public Type<UndoPayload> type() {
        return TYPE;
    }

    static void handle(UndoPayload payload, IPayloadContext context) {
        if (!GadgetSettingsPayload.heldTool(context.player()).isEmpty()) {
            UndoHistory.undoLast(context.player());
        }
    }
}
