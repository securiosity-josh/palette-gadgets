package com.joshuaberry.builderstools.area;

import java.util.Locale;

import com.mojang.serialization.Codec;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.util.ByIdMap;
import net.minecraft.util.StringRepresentable;

/** The shapes the Building Tool can make. {@link BuildShape} works out the positions. */
public enum BuildMode implements StringRepresentable {
    /** Flat on the clicked side. First, so it is the default. */
    AREA,
    /** From the clicked side to the player. */
    TO_ME,
    COLUMN,
    ROW,
    WALL,
    FLOOR,
    STAIRS,
    /** Covers blocks of the clicked type. The only one that uses the fuzzy and connected settings. */
    SURFACE,
    /** Like AREA, but only every other block. */
    GRID;

    /** Saved by name, so reordering or adding modes doesn't change existing tools. Renaming one would lose them. */
    public static final Codec<BuildMode> CODEC = StringRepresentable.fromEnum(BuildMode::values);
    public static final StreamCodec<ByteBuf, BuildMode> STREAM_CODEC = ByteBufCodecs.idMapper(
            ByIdMap.continuous(BuildMode::ordinal, values(), ByIdMap.OutOfBoundsStrategy.ZERO), BuildMode::ordinal);

    @Override
    public String getSerializedName() {
        return name().toLowerCase(Locale.ROOT);
    }

    public Component displayName() {
        return Component.translatable("builderstools.mode." + getSerializedName());
    }

    public Component description() {
        return Component.translatable("builderstools.mode." + getSerializedName() + ".tooltip");
    }

    /** Whether the size is a length rather than the sides of a square. */
    public boolean isLine() {
        return this == COLUMN || this == ROW || this == STAIRS;
    }

    public boolean usesSize() {
        return this != TO_ME;
    }
}
