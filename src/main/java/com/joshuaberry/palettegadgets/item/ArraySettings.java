package com.joshuaberry.palettegadgets.item;

import java.util.stream.IntStream;

import com.joshuaberry.palettegadgets.area.PolarCopy;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;

/**
 * The settings only the Polar Array Gadget has. Values out of range are corrected, as in {@link RingSettings}.
 *
 * @param copies         how many times the region appears around the circle
 * @param startAngle     how many degrees the first copy is turned. Not used while the original counts, as that is the first copy
 * @param originalCounts whether the original is one of the copies, so that one fewer is built
 * @param wallRadius     radius of a round wall to put the copies against, or 0 to leave them at the distance of the original
 * @param exchange       whether to swap existing blocks, instead of placing new ones
 * @param setCenter      whether sneak + right-click sets the center, instead of the region's corners
 */
public record ArraySettings(int copies, int startAngle, boolean originalCounts, int wallRadius, boolean exchange, boolean setCenter) {
    public static final int MIN_COPIES = 2;
    public static final int MAX_COPIES = 64;
    public static final int MAX_WALL_RADIUS = RingSettings.MAX_DIAMETER / 2;
    public static final ArraySettings DEFAULT = new ArraySettings(4, 0, true, 0, false, false);

    public static final Codec<ArraySettings> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Codec.INT.fieldOf("copies").forGetter(ArraySettings::copies),
            Codec.INT.fieldOf("start_angle").forGetter(ArraySettings::startAngle),
            Codec.BOOL.fieldOf("original_counts").forGetter(ArraySettings::originalCounts),
            Codec.INT.fieldOf("wall_radius").forGetter(ArraySettings::wallRadius),
            Codec.BOOL.fieldOf("exchange").forGetter(ArraySettings::exchange),
            Codec.BOOL.fieldOf("set_center").forGetter(ArraySettings::setCenter)
    ).apply(instance, ArraySettings::new));

    public static final StreamCodec<ByteBuf, ArraySettings> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, ArraySettings::copies,
            ByteBufCodecs.VAR_INT, ArraySettings::startAngle,
            ByteBufCodecs.BOOL, ArraySettings::originalCounts,
            ByteBufCodecs.VAR_INT, ArraySettings::wallRadius,
            ByteBufCodecs.BOOL, ArraySettings::exchange,
            ByteBufCodecs.BOOL, ArraySettings::setCenter,
            ArraySettings::new);

    public ArraySettings {
        copies = Math.clamp(copies, MIN_COPIES, MAX_COPIES);
        startAngle = Math.clamp(startAngle, 0, 359);
        wallRadius = Math.clamp(wallRadius, 0, MAX_WALL_RADIUS);
        if (wallRadius < RingSettings.MIN_DIAMETER / 2) {
            wallRadius = 0;
        }
    }

    /** How many copies are built. */
    public int built() {
        return originalCounts ? copies - 1 : copies;
    }

    /** The start angle that is really used. */
    public int turn() {
        return originalCounts ? 0 : startAngle;
    }

    /** How many of the built copies are at an angle that doesn't fit the grid, so that their blocks have to be rounded. */
    public int approximate() {
        return (int) IntStream.range(copies - built(), copies).filter(i -> !PolarCopy.of(i, copies, turn()).exact()).count();
    }

    public ArraySettings withCopies(int copies) {
        return new ArraySettings(copies, startAngle, originalCounts, wallRadius, exchange, setCenter);
    }

    public ArraySettings withStartAngle(int startAngle) {
        return new ArraySettings(copies, startAngle, originalCounts, wallRadius, exchange, setCenter);
    }

    public ArraySettings withOriginalCounts(boolean originalCounts) {
        return new ArraySettings(copies, startAngle, originalCounts, wallRadius, exchange, setCenter);
    }

    public ArraySettings withWallRadius(int wallRadius) {
        return new ArraySettings(copies, startAngle, originalCounts, wallRadius, exchange, setCenter);
    }

    public ArraySettings withExchange(boolean exchange) {
        return new ArraySettings(copies, startAngle, originalCounts, wallRadius, exchange, setCenter);
    }

    public ArraySettings withSetCenter(boolean setCenter) {
        return new ArraySettings(copies, startAngle, originalCounts, wallRadius, exchange, setCenter);
    }
}
