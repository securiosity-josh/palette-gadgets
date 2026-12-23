package com.joshuaberry.palettegadgets.network;

import java.util.List;

import com.joshuaberry.palettegadgets.PaletteGadgets;
import com.joshuaberry.palettegadgets.client.SwapAnimation;

import io.netty.buffer.ByteBuf;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/**
 * Sent from server to nearby clients when a tool changes blocks, so they can animate it.
 *
 * @param placed whether the blocks are new ones popping in, rather than old ones shrinking away
 */
public record SwapEffectPayload(boolean placed, List<Swap> swaps) implements CustomPacketPayload {
    private static final double VISIBLE_DISTANCE = 96;

    public static final Type<SwapEffectPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(PaletteGadgets.MOD_ID, "swap_effect"));

    /** @param shown the block to animate: the new one if it was placed, otherwise the old one */
    public record Swap(BlockPos pos, Direction side, BlockState shown) {
        private static final StreamCodec<ByteBuf, Swap> STREAM_CODEC = StreamCodec.composite(
                BlockPos.STREAM_CODEC, Swap::pos,
                Direction.STREAM_CODEC, Swap::side,
                ByteBufCodecs.idMapper(Block.BLOCK_STATE_REGISTRY), Swap::shown,
                Swap::new);
    }

    public static final StreamCodec<ByteBuf, SwapEffectPayload> STREAM_CODEC =
            StreamCodec.composite(
                    ByteBufCodecs.BOOL, SwapEffectPayload::placed,
                    Swap.STREAM_CODEC.apply(ByteBufCodecs.list()), SwapEffectPayload::swaps,
                    SwapEffectPayload::new);

    @Override
    public Type<SwapEffectPayload> type() {
        return TYPE;
    }

    /** Minecraft sends block changes at the end of the tick, so this arrives just before the new blocks show up. */
    public static void send(ServerLevel level, boolean placed, List<Swap> swaps) {
        BlockPos pos = swaps.getFirst().pos();
        PacketDistributor.sendToPlayersNear(level, null, pos.getX(), pos.getY(), pos.getZ(), VISIBLE_DISTANCE, new SwapEffectPayload(placed, swaps));
    }

    /**
     * Only ever runs on a client. The server registers this method too, but Java doesn't load the client class
     * mentioned inside until the method runs. Registering {@code SwapAnimation::add} directly would crash a server.
     */
    static void handle(SwapEffectPayload payload, IPayloadContext context) {
        SwapAnimation.add(payload.placed(), payload.swaps());
    }
}
