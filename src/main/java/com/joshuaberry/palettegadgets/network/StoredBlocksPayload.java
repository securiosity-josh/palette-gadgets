package com.joshuaberry.palettegadgets.network;

import java.util.HashMap;
import java.util.Map;

import com.joshuaberry.palettegadgets.PaletteGadgets;
import com.joshuaberry.palettegadgets.placement.NetworkLinks;
import com.joshuaberry.palettegadgets.placement.StoredBlocks;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/**
 * Sent from server to client: how many of the held gadget's blocks are in storage, and whether its network can be
 * reached. See {@link StoredBlocks}. */
public record StoredBlocksPayload(Map<ResourceLocation, Integer> counts, NetworkLinks.Status network) implements CustomPacketPayload {
    public static final Type<StoredBlocksPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(PaletteGadgets.MOD_ID, "stored_blocks"));

    public static final StreamCodec<ByteBuf, StoredBlocksPayload> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.map(HashMap::new, ResourceLocation.STREAM_CODEC, ByteBufCodecs.VAR_INT), StoredBlocksPayload::counts,
            ByteBufCodecs.idMapper(id -> NetworkLinks.Status.values()[id], NetworkLinks.Status::ordinal), StoredBlocksPayload::network,
            StoredBlocksPayload::new);

    @Override
    public Type<StoredBlocksPayload> type() {
        return TYPE;
    }

    static void handle(StoredBlocksPayload payload, IPayloadContext context) {
        StoredBlocks.receive(payload);
    }
}
