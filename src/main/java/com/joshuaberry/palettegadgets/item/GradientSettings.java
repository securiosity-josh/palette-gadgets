package com.joshuaberry.palettegadgets.item;

import java.util.Optional;

import com.joshuaberry.palettegadgets.area.FadeDirection;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;

/**
 * The settings only the Gradient Gadget has. The points the player clicked are separate, in {@link GradientPoints}, so that a
 * change in the menu can't put back an older point.
 *
 * @param direction    which way to fade
 * @param blendWidth   how much of the way is a fade, from 0 to 100 percent
 * @param exchange     whether to swap existing blocks, instead of placing new ones
 * @param setDirection whether sneak + right-click sets the start, end or center, instead of the area's corners
 * @param paletteA     name of the saved palette to start with. Empty if not chosen
 * @param paletteB     name of the saved palette to end with
 */
public record GradientSettings(FadeDirection direction, int blendWidth, boolean exchange, boolean setDirection, String paletteA, String paletteB) {
    /** Exchanges by default, as you can only click corners on blocks that exist. */
    public static final GradientSettings DEFAULT = new GradientSettings(FadeDirection.LINEAR, 100, true, false, "", "");

    public static final Codec<GradientSettings> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            // Tools from before there was a vertical direction only have "radial". Without reading that, they would be lost.
            FadeDirection.CODEC.optionalFieldOf("direction").forGetter(settings -> Optional.of(settings.direction())),
            Codec.BOOL.optionalFieldOf("radial", false).forGetter(settings -> false),
            Codec.INT.fieldOf("blend_width").forGetter(GradientSettings::blendWidth),
            Codec.BOOL.fieldOf("exchange").forGetter(GradientSettings::exchange),
            Codec.BOOL.fieldOf("set_direction").forGetter(GradientSettings::setDirection),
            Codec.STRING.fieldOf("palette_a").forGetter(GradientSettings::paletteA),
            Codec.STRING.fieldOf("palette_b").forGetter(GradientSettings::paletteB)
    ).apply(instance, (direction, radial, blendWidth, exchange, setDirection, paletteA, paletteB) -> new GradientSettings(
            direction.orElse(radial ? FadeDirection.RADIAL : FadeDirection.LINEAR), blendWidth, exchange, setDirection, paletteA, paletteB)));

    public static final StreamCodec<ByteBuf, GradientSettings> STREAM_CODEC = StreamCodec.composite(
            FadeDirection.STREAM_CODEC, GradientSettings::direction,
            ByteBufCodecs.VAR_INT, GradientSettings::blendWidth,
            ByteBufCodecs.BOOL, GradientSettings::exchange,
            ByteBufCodecs.BOOL, GradientSettings::setDirection,
            ByteBufCodecs.stringUtf8(64), GradientSettings::paletteA,
            ByteBufCodecs.stringUtf8(64), GradientSettings::paletteB,
            GradientSettings::new);

    public GradientSettings {
        blendWidth = Math.clamp(blendWidth, 0, 100);
    }

    public boolean radial() {
        return direction == FadeDirection.RADIAL;
    }

    public GradientSettings withDirection(FadeDirection direction) {
        return new GradientSettings(direction, blendWidth, exchange, setDirection, paletteA, paletteB);
    }

    public GradientSettings withBlendWidth(int blendWidth) {
        return new GradientSettings(direction, blendWidth, exchange, setDirection, paletteA, paletteB);
    }

    public GradientSettings withExchange(boolean exchange) {
        return new GradientSettings(direction, blendWidth, exchange, setDirection, paletteA, paletteB);
    }

    public GradientSettings withSetDirection(boolean setDirection) {
        return new GradientSettings(direction, blendWidth, exchange, setDirection, paletteA, paletteB);
    }

    public GradientSettings withPalettes(String paletteA, String paletteB) {
        return new GradientSettings(direction, blendWidth, exchange, setDirection, paletteA, paletteB);
    }
}
