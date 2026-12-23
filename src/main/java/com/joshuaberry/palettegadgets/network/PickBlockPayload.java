package com.joshuaberry.palettegadgets.network;

import com.joshuaberry.palettegadgets.PaletteGadgets;
import com.joshuaberry.palettegadgets.item.PaletteGadgetItem;
import com.joshuaberry.palettegadgets.item.RingGadgetItem;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/**
 * Sent from client to server to pick the block the player is looking at with the Ring Gadget, where sneak + right-click
 * sets the center instead. The server works out what they are looking at itself.
 */
public record PickBlockPayload() implements CustomPacketPayload {
    public static final Type<PickBlockPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(PaletteGadgets.MOD_ID, "pick_block"));
    public static final StreamCodec<ByteBuf, PickBlockPayload> STREAM_CODEC = StreamCodec.unit(new PickBlockPayload());

    @Override
    public Type<PickBlockPayload> type() {
        return TYPE;
    }

    static void handle(PickBlockPayload payload, IPayloadContext context) {
        ItemStack tool = context.player().getMainHandItem();
        if (tool.getItem() instanceof RingGadgetItem) {
            PaletteGadgetItem.selectAimedBlock(context.player(), tool);
        }
    }
}
