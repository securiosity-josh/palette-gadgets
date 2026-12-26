package com.joshuaberry.palettegadgets.item;

import java.util.Optional;

import com.joshuaberry.palettegadgets.area.FadeDirection;
import com.joshuaberry.palettegadgets.area.Gradient;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import io.netty.buffer.ByteBuf;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.structure.BoundingBox;

/**
 * The points the player has set for a gradient. The direction is optional: a linear one then runs from the first corner to
 * the second, a vertical one from the bottom of the area to the top, and a radial one starts in the middle of the area.
 */
public record GradientPoints(ResourceKey<Level> dimension, Optional<BlockPos> corner1, Optional<BlockPos> corner2,
        Optional<BlockPos> start, Optional<BlockPos> end, Optional<BlockPos> center) {
    public static final Codec<GradientPoints> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            ResourceKey.codec(Registries.DIMENSION).fieldOf("dimension").forGetter(GradientPoints::dimension),
            BlockPos.CODEC.optionalFieldOf("corner1").forGetter(GradientPoints::corner1),
            BlockPos.CODEC.optionalFieldOf("corner2").forGetter(GradientPoints::corner2),
            BlockPos.CODEC.optionalFieldOf("start").forGetter(GradientPoints::start),
            BlockPos.CODEC.optionalFieldOf("end").forGetter(GradientPoints::end),
            BlockPos.CODEC.optionalFieldOf("center").forGetter(GradientPoints::center)
    ).apply(instance, GradientPoints::new));

    private static final StreamCodec<ByteBuf, Optional<BlockPos>> POINT_STREAM_CODEC = ByteBufCodecs.optional(BlockPos.STREAM_CODEC);
    public static final StreamCodec<ByteBuf, GradientPoints> STREAM_CODEC = StreamCodec.composite(
            ResourceKey.streamCodec(Registries.DIMENSION), GradientPoints::dimension,
            POINT_STREAM_CODEC, GradientPoints::corner1,
            POINT_STREAM_CODEC, GradientPoints::corner2,
            POINT_STREAM_CODEC, GradientPoints::start,
            POINT_STREAM_CODEC, GradientPoints::end,
            POINT_STREAM_CODEC, GradientPoints::center,
            GradientPoints::new);

    public static GradientPoints none(ResourceKey<Level> dimension) {
        return new GradientPoints(dimension, Optional.empty(), Optional.empty(), Optional.empty(), Optional.empty(), Optional.empty());
    }

    /** Sets the second corner, or starts a new area if there already is one. A new area needs a new direction too. */
    public GradientPoints withNextCorner(BlockPos pos) {
        return corner1.isPresent() && corner2.isEmpty()
                ? new GradientPoints(dimension, corner1, Optional.of(pos), start, end, center)
                : new GradientPoints(dimension, Optional.of(pos), Optional.empty(), Optional.empty(), Optional.empty(), Optional.empty());
    }

    /** Sets the end, or a new start if there already is one. */
    public GradientPoints withNextEnd(BlockPos pos) {
        return start.isPresent() && end.isEmpty()
                ? new GradientPoints(dimension, corner1, corner2, start, Optional.of(pos), center)
                : new GradientPoints(dimension, corner1, corner2, Optional.of(pos), Optional.empty(), center);
    }

    public GradientPoints withCenter(BlockPos pos) {
        return new GradientPoints(dimension, corner1, corner2, start, end, Optional.of(pos));
    }

    /** The area, if both corners are set. */
    public Optional<BoundingBox> area() {
        return corner1.flatMap(first -> corner2.map(second -> BoundingBox.fromCorners(first, second)));
    }

    /** The direction, if both corners are set. */
    public Optional<Gradient> gradient(GradientSettings settings) {
        return area().map(area -> {
            if (settings.direction() == FadeDirection.LINEAR) {
                return new Gradient(false, start.or(this::corner1).orElseThrow(), end.or(this::corner2).orElseThrow(), settings.blendWidth());
            }
            if (settings.direction() == FadeDirection.VERTICAL) {
                // Exactly above each other, even if the player clicked slightly to the side. Otherwise the layers would be tilted.
                BlockPos column = start.or(this::corner1).orElseThrow();
                return new Gradient(false, column.atY(start.map(BlockPos::getY).orElse(area.minY())),
                        column.atY(end.map(BlockPos::getY).orElse(area.maxY())), settings.blendWidth());
            }
            BlockPos from = center.orElse(area.getCenter());
            // It should be finished exactly at the furthest corner.
            BlockPos furthest = new BlockPos(
                    from.getX() - area.minX() > area.maxX() - from.getX() ? area.minX() : area.maxX(),
                    from.getY() - area.minY() > area.maxY() - from.getY() ? area.minY() : area.maxY(),
                    from.getZ() - area.minZ() > area.maxZ() - from.getZ() ? area.minZ() : area.maxZ());
            return new Gradient(true, from, furthest, settings.blendWidth());
        });
    }
}
