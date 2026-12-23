package com.joshuaberry.palettegadgets.area;

import java.util.Locale;

import com.mojang.serialization.Codec;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.util.ByIdMap;
import net.minecraft.util.StringRepresentable;

/** Which way a gradient goes. */
public enum FadeDirection implements StringRepresentable {
    /** Straight from a start to an end, at any angle. */
    LINEAR,
    /** Straight up or down, so every layer has its own mix. Only the heights of the start and end matter. */
    VERTICAL,
    /** From a center, the same in all directions. */
    RADIAL;

    public static final Codec<FadeDirection> CODEC = StringRepresentable.fromEnum(FadeDirection::values);
    public static final StreamCodec<ByteBuf, FadeDirection> STREAM_CODEC = ByteBufCodecs.idMapper(
            ByIdMap.continuous(FadeDirection::ordinal, values(), ByIdMap.OutOfBoundsStrategy.ZERO), FadeDirection::ordinal);

    @Override
    public String getSerializedName() {
        return name().toLowerCase(Locale.ROOT);
    }
}
