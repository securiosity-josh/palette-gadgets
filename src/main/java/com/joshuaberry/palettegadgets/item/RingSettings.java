package com.joshuaberry.palettegadgets.item;

import com.joshuaberry.palettegadgets.area.RingShape;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;

/**
 * The settings only the Ring Gadget has. Values out of range are corrected rather than refused, whether they come from the
 * menu, a broken client or a saved item.
 *
 * @param diameter  always odd, so there is a single center block
 * @param thickness from 1 to a solid disc
 * @param height    how many layers to build upwards
 * @param exchange  whether to swap existing blocks, instead of placing new ones
 */
public record RingSettings(int diameter, int thickness, int height, boolean exchange) {
    public static final int MIN_DIAMETER = 3;
    public static final int MAX_DIAMETER = 65;
    public static final int MAX_HEIGHT = 32;
    public static final RingSettings DEFAULT = new RingSettings(9, 1, 1, false);

    public static final Codec<RingSettings> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Codec.INT.fieldOf("diameter").forGetter(RingSettings::diameter),
            Codec.INT.fieldOf("thickness").forGetter(RingSettings::thickness),
            Codec.INT.fieldOf("height").forGetter(RingSettings::height),
            Codec.BOOL.fieldOf("exchange").forGetter(RingSettings::exchange)
    ).apply(instance, RingSettings::new));

    public static final StreamCodec<ByteBuf, RingSettings> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, RingSettings::diameter,
            ByteBufCodecs.VAR_INT, RingSettings::thickness,
            ByteBufCodecs.VAR_INT, RingSettings::height,
            ByteBufCodecs.BOOL, RingSettings::exchange,
            RingSettings::new);

    public RingSettings {
        diameter = Math.clamp(diameter, MIN_DIAMETER, MAX_DIAMETER);
        if (diameter % 2 == 0) {
            diameter--;
        }
        thickness = Math.clamp(thickness, 1, RingShape.maxThickness(diameter));
        height = Math.clamp(height, 1, MAX_HEIGHT);
    }

    public RingShape shape() {
        return new RingShape(diameter, thickness);
    }

    public boolean isSolid() {
        return thickness == RingShape.maxThickness(diameter);
    }

    public RingSettings withDiameter(int diameter) {
        return new RingSettings(diameter, thickness, height, exchange);
    }

    public RingSettings withThickness(int thickness) {
        return new RingSettings(diameter, thickness, height, exchange);
    }

    public RingSettings withHeight(int height) {
        return new RingSettings(diameter, thickness, height, exchange);
    }

    public RingSettings withExchange(boolean exchange) {
        return new RingSettings(diameter, thickness, height, exchange);
    }
}
