package com.joshuaberry.palettegadgets.item;

import com.joshuaberry.palettegadgets.palette.Clumping;
import com.joshuaberry.palettegadgets.registry.ModDataComponents;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.item.ItemStack;

/**
 * Everything the settings menu can change on a tool.
 *
 * @param area      side length of the area, from 1 to {@link #MAX_AREA}
 * @param fuzzy     whether exchanging swaps every block, not only the clicked type
 * @param connected whether exchanging only spreads through touching blocks
 * @param locked    whether the palette's ratio is locked
 * @param random    whether to mix blocks from the hotbar, rather than use only the picked block
 * @param clumping  how much a random mix gathers into patches
 * @param fluids    whether to aim at the surface of water and lava, instead of at what is behind it
 * @param ring      size and action of the Ring Gadget
 * @param gradient  settings of the Gradient Gadget
 * @param array     settings of the Polar Array Gadget
 */
public record GadgetSettings(int area, boolean fuzzy, boolean connected, boolean locked, boolean random, Clumping clumping, boolean fluids, RingSettings ring,
        GradientSettings gradient, ArraySettings array) {
    public static final int MAX_AREA = 16;

    /** Saves the area as a number. Also reads names like "5x5", which earlier test versions used. */
    public static final Codec<Integer> AREA_CODEC = Codec.withAlternative(Codec.intRange(1, MAX_AREA),
            Codec.STRING.comapFlatMap(GadgetSettings::parseOldArea, area -> area + "x" + area));

    /** Sends the values one after another. Written out because StreamCodec.composite can't handle this many. */
    public static final StreamCodec<ByteBuf, GadgetSettings> STREAM_CODEC = StreamCodec.of(GadgetSettings::write, GadgetSettings::read);

    private static void write(ByteBuf buffer, GadgetSettings settings) {
        ByteBufCodecs.VAR_INT.encode(buffer, settings.area);
        buffer.writeBoolean(settings.fuzzy);
        buffer.writeBoolean(settings.connected);
        buffer.writeBoolean(settings.locked);
        buffer.writeBoolean(settings.random);
        Clumping.STREAM_CODEC.encode(buffer, settings.clumping);
        buffer.writeBoolean(settings.fluids);
        RingSettings.STREAM_CODEC.encode(buffer, settings.ring);
        GradientSettings.STREAM_CODEC.encode(buffer, settings.gradient);
        ArraySettings.STREAM_CODEC.encode(buffer, settings.array);
    }

    /** Must read in the same order as {@link #write}. */
    private static GadgetSettings read(ByteBuf buffer) {
        return new GadgetSettings(ByteBufCodecs.VAR_INT.decode(buffer), buffer.readBoolean(), buffer.readBoolean(), buffer.readBoolean(),
                buffer.readBoolean(), Clumping.STREAM_CODEC.decode(buffer), buffer.readBoolean(),
                RingSettings.STREAM_CODEC.decode(buffer), GradientSettings.STREAM_CODEC.decode(buffer), ArraySettings.STREAM_CODEC.decode(buffer));
    }

    /** Keeps the area in range, whatever a broken or modified client sends. */
    public GadgetSettings {
        area = Math.clamp(area, 1, MAX_AREA);
    }

    private static DataResult<Integer> parseOldArea(String name) {
        try {
            return DataResult.success(Math.clamp(Integer.parseInt(name.substring(0, name.indexOf('x'))), 1, MAX_AREA));
        } catch (IndexOutOfBoundsException | NumberFormatException e) {
            return DataResult.error(() -> "Not an area: " + name);
        }
    }

    public static GadgetSettings of(ItemStack tool) {
        return new GadgetSettings(
                tool.getOrDefault(ModDataComponents.AREA, 1),
                tool.getOrDefault(ModDataComponents.FUZZY, false), // off by default, as it is easier to regret
                tool.getOrDefault(ModDataComponents.CONNECTED, true),
                tool.has(ModDataComponents.LOCKED_PALETTE),
                tool.getOrDefault(ModDataComponents.RANDOM, true),
                tool.getOrDefault(ModDataComponents.CLUMPING, Clumping.OFF),
                tool.getOrDefault(ModDataComponents.FLUIDS, false),
                tool.getOrDefault(ModDataComponents.RING, RingSettings.DEFAULT),
                tool.getOrDefault(ModDataComponents.GRADIENT, GradientSettings.DEFAULT),
                tool.getOrDefault(ModDataComponents.ARRAY, ArraySettings.DEFAULT));
    }

    public GadgetSettings withArea(int area) {
        return new GadgetSettings(area, fuzzy, connected, locked, random, clumping, fluids, ring, gradient, array);
    }

    public GadgetSettings withFuzzy(boolean fuzzy) {
        return new GadgetSettings(area, fuzzy, connected, locked, random, clumping, fluids, ring, gradient, array);
    }

    public GadgetSettings withConnected(boolean connected) {
        return new GadgetSettings(area, fuzzy, connected, locked, random, clumping, fluids, ring, gradient, array);
    }

    public GadgetSettings withLocked(boolean locked) {
        return new GadgetSettings(area, fuzzy, connected, locked, random, clumping, fluids, ring, gradient, array);
    }

    public GadgetSettings withRandom(boolean random) {
        return new GadgetSettings(area, fuzzy, connected, locked, random, clumping, fluids, ring, gradient, array);
    }

    public GadgetSettings withClumping(Clumping clumping) {
        return new GadgetSettings(area, fuzzy, connected, locked, random, clumping, fluids, ring, gradient, array);
    }

    public GadgetSettings withFluids(boolean fluids) {
        return new GadgetSettings(area, fuzzy, connected, locked, random, clumping, fluids, ring, gradient, array);
    }

    public GadgetSettings withRing(RingSettings ring) {
        return new GadgetSettings(area, fuzzy, connected, locked, random, clumping, fluids, ring, gradient, array);
    }

    public GadgetSettings withArray(ArraySettings array) {
        return new GadgetSettings(area, fuzzy, connected, locked, random, clumping, fluids, ring, gradient, array);
    }

    public GadgetSettings withGradient(GradientSettings gradient) {
        return new GadgetSettings(area, fuzzy, connected, locked, random, clumping, fluids, ring, gradient, array);
    }
}
