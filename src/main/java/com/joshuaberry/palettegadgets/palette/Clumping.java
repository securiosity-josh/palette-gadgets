package com.joshuaberry.palettegadgets.palette;

import java.util.Locale;

import com.mojang.serialization.Codec;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.util.ByIdMap;
import net.minecraft.util.StringRepresentable;

/** How much a random mix gathers into patches. {@link ClumpedPicker} does the work. */
public enum Clumping implements StringRepresentable {
    /** Every block is picked separately, by {@link WeightedPicker}. */
    OFF(0),
    LOW(4),
    MEDIUM(8),
    HIGH(16);

    public static final Codec<Clumping> CODEC = StringRepresentable.fromEnum(Clumping::values);
    public static final StreamCodec<ByteBuf, Clumping> STREAM_CODEC = ByteBufCodecs.idMapper(
            ByIdMap.continuous(Clumping::ordinal, values(), ByIdMap.OutOfBoundsStrategy.ZERO), Clumping::ordinal);

    private final int scale;

    Clumping(int scale) {
        this.scale = scale;
    }

    /** How far the noise is stretched, in blocks. Patches are roughly this wide. */
    public int scale() {
        return scale;
    }

    /** The next setting up or down, stopping at the ends. */
    public Clumping step(int by) {
        return values()[Math.clamp(ordinal() + by, 0, values().length - 1)];
    }

    @Override
    public String getSerializedName() {
        return name().toLowerCase(Locale.ROOT);
    }

    public Component displayName() {
        return Component.translatable("palettegadgets.clumping." + getSerializedName());
    }

    public Component description() {
        return Component.translatable("palettegadgets.clumping." + getSerializedName() + ".tooltip");
    }
}
