package com.joshuaberry.builderstools.item;

import com.joshuaberry.builderstools.area.BuildMode;
import com.joshuaberry.builderstools.palette.Clumping;
import com.joshuaberry.builderstools.registry.ModDataComponents;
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
 * @param mode      the shape to build. Only the Building Tool uses it
 * @param ring      size and action of the Ring Tool
 * @param gradient  settings of the Gradient Tool
 */
public record ToolSettings(int area, boolean fuzzy, boolean connected, boolean locked, boolean random, BuildMode mode, Clumping clumping, boolean fluids, RingSettings ring,
        GradientSettings gradient) {
    public static final int MAX_AREA = 16;

    /** Saves the area as a number. Also reads names like "5x5", which earlier test versions used. */
    public static final Codec<Integer> AREA_CODEC = Codec.withAlternative(Codec.intRange(1, MAX_AREA),
            Codec.STRING.comapFlatMap(ToolSettings::parseOldArea, area -> area + "x" + area));

    /** Sends the values one after another. Written out because StreamCodec.composite can't handle this many. */
    public static final StreamCodec<ByteBuf, ToolSettings> STREAM_CODEC = StreamCodec.of(ToolSettings::write, ToolSettings::read);

    private static void write(ByteBuf buffer, ToolSettings settings) {
        ByteBufCodecs.VAR_INT.encode(buffer, settings.area);
        buffer.writeBoolean(settings.fuzzy);
        buffer.writeBoolean(settings.connected);
        buffer.writeBoolean(settings.locked);
        buffer.writeBoolean(settings.random);
        BuildMode.STREAM_CODEC.encode(buffer, settings.mode);
        Clumping.STREAM_CODEC.encode(buffer, settings.clumping);
        buffer.writeBoolean(settings.fluids);
        RingSettings.STREAM_CODEC.encode(buffer, settings.ring);
        GradientSettings.STREAM_CODEC.encode(buffer, settings.gradient);
    }

    /** Must read in the same order as {@link #write}. */
    private static ToolSettings read(ByteBuf buffer) {
        return new ToolSettings(ByteBufCodecs.VAR_INT.decode(buffer), buffer.readBoolean(), buffer.readBoolean(), buffer.readBoolean(),
                buffer.readBoolean(), BuildMode.STREAM_CODEC.decode(buffer), Clumping.STREAM_CODEC.decode(buffer), buffer.readBoolean(),
                RingSettings.STREAM_CODEC.decode(buffer), GradientSettings.STREAM_CODEC.decode(buffer));
    }

    /** Keeps the area in range, whatever a broken or modified client sends. */
    public ToolSettings {
        area = Math.clamp(area, 1, MAX_AREA);
    }

    private static DataResult<Integer> parseOldArea(String name) {
        try {
            return DataResult.success(Math.clamp(Integer.parseInt(name.substring(0, name.indexOf('x'))), 1, MAX_AREA));
        } catch (IndexOutOfBoundsException | NumberFormatException e) {
            return DataResult.error(() -> "Not an area: " + name);
        }
    }

    public static ToolSettings of(ItemStack tool) {
        return new ToolSettings(
                tool.getOrDefault(ModDataComponents.AREA, 1),
                tool.getOrDefault(ModDataComponents.FUZZY, false), // off by default, as it is easier to regret
                tool.getOrDefault(ModDataComponents.CONNECTED, true),
                tool.has(ModDataComponents.LOCKED_PALETTE),
                tool.getOrDefault(ModDataComponents.RANDOM, true),
                tool.getOrDefault(ModDataComponents.BUILD_MODE, BuildMode.AREA),
                tool.getOrDefault(ModDataComponents.CLUMPING, Clumping.OFF),
                tool.getOrDefault(ModDataComponents.FLUIDS, false),
                tool.getOrDefault(ModDataComponents.RING, RingSettings.DEFAULT),
                tool.getOrDefault(ModDataComponents.GRADIENT, GradientSettings.DEFAULT));
    }

    public ToolSettings withArea(int area) {
        return new ToolSettings(area, fuzzy, connected, locked, random, mode, clumping, fluids, ring, gradient);
    }

    public ToolSettings withFuzzy(boolean fuzzy) {
        return new ToolSettings(area, fuzzy, connected, locked, random, mode, clumping, fluids, ring, gradient);
    }

    public ToolSettings withConnected(boolean connected) {
        return new ToolSettings(area, fuzzy, connected, locked, random, mode, clumping, fluids, ring, gradient);
    }

    public ToolSettings withLocked(boolean locked) {
        return new ToolSettings(area, fuzzy, connected, locked, random, mode, clumping, fluids, ring, gradient);
    }

    public ToolSettings withRandom(boolean random) {
        return new ToolSettings(area, fuzzy, connected, locked, random, mode, clumping, fluids, ring, gradient);
    }

    public ToolSettings withMode(BuildMode mode) {
        return new ToolSettings(area, fuzzy, connected, locked, random, mode, clumping, fluids, ring, gradient);
    }

    public ToolSettings withClumping(Clumping clumping) {
        return new ToolSettings(area, fuzzy, connected, locked, random, mode, clumping, fluids, ring, gradient);
    }

    public ToolSettings withFluids(boolean fluids) {
        return new ToolSettings(area, fuzzy, connected, locked, random, mode, clumping, fluids, ring, gradient);
    }

    public ToolSettings withRing(RingSettings ring) {
        return new ToolSettings(area, fuzzy, connected, locked, random, mode, clumping, fluids, ring, gradient);
    }

    public ToolSettings withGradient(GradientSettings gradient) {
        return new ToolSettings(area, fuzzy, connected, locked, random, mode, clumping, fluids, ring, gradient);
    }
}
