package com.joshuaberry.palettegadgets.item;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import com.joshuaberry.palettegadgets.placement.CopiedBlocks;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import io.netty.buffer.ByteBuf;
import net.minecraft.commands.arguments.blocks.BlockStateParser;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;

/**
 * Blocks copied from the world, at positions relative to the center of a polar array. Holds only how the blocks look, never what
 * they store.
 *
 * <p>It is saved on the item, and Minecraft sends items to clients often, so it is kept small: a list of the different blocks, and
 * one line through the whole box as pairs of "how many" and "which one". An immutable class, as data components must be. Not a
 * record because of the array.
 */
public final class CapturedRegion {
    /** The most blocks to copy, not counting air. */
    public static final int MAX_BLOCKS = 4096;
    /** The most positions to look at, counting air. */
    public static final int MAX_VOLUME = 64_000;

    /**
     * Blocks as text, like in commands. If a mod is removed its blocks turn into air, where an unknown block would otherwise make
     * Minecraft fail to load the whole tool.
     */
    private static final Codec<BlockState> STATE_CODEC = Codec.STRING.xmap(CapturedRegion::parse, BlockStateParser::serialize);

    public static final Codec<CapturedRegion> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            BlockPos.CODEC.fieldOf("from").forGetter(region -> region.from),
            BlockPos.CODEC.fieldOf("size").forGetter(region -> region.size),
            STATE_CODEC.listOf().fieldOf("blocks").forGetter(region -> region.palette),
            Codec.INT_STREAM.xmap(java.util.stream.IntStream::toArray, Arrays::stream).fieldOf("runs").forGetter(region -> region.runs)
    ).apply(instance, CapturedRegion::new));

    public static final StreamCodec<ByteBuf, CapturedRegion> STREAM_CODEC = StreamCodec.composite(
            BlockPos.STREAM_CODEC, region -> region.from,
            BlockPos.STREAM_CODEC, region -> region.size,
            ByteBufCodecs.idMapper(Block.BLOCK_STATE_REGISTRY).apply(ByteBufCodecs.list(MAX_BLOCKS + 1)), region -> region.palette,
            ByteBufCodecs.VAR_INT.apply(ByteBufCodecs.list(2 * MAX_VOLUME)).map(
                    list -> list.stream().mapToInt(Integer::intValue).toArray(), runs -> Arrays.stream(runs).boxed().toList()), region -> region.runs,
            CapturedRegion::new);

    private final BlockPos from;
    private final BlockPos size;
    private final List<BlockState> palette;
    private final int[] runs;
    /** Unpacked when first needed. */
    private Map<BlockPos, BlockState> blocks;

    private CapturedRegion(BlockPos from, BlockPos size, List<BlockState> palette, int[] runs) {
        this.from = from;
        this.size = size;
        this.palette = List.copyOf(palette);
        this.runs = runs;
    }

    /** @param blocks what to store, relative to the center */
    public static CapturedRegion of(BlockPos from, BlockPos size, Map<BlockPos, BlockState> blocks) {
        List<BlockState> palette = new ArrayList<>(List.of(Blocks.AIR.defaultBlockState()));
        Map<BlockState, Integer> ids = new LinkedHashMap<>(Map.of(Blocks.AIR.defaultBlockState(), 0));
        List<Integer> runs = new ArrayList<>();
        int volume = size.getX() * size.getY() * size.getZ();
        int length = 0;
        int current = 0;
        for (int i = 0; i < volume; i++) {
            BlockState state = blocks.getOrDefault(position(from, size, i), Blocks.AIR.defaultBlockState());
            int id = ids.computeIfAbsent(state, added -> {
                palette.add(added);
                return palette.size() - 1;
            });
            if (id != current) {
                runs.add(length);
                runs.add(current);
                current = id;
                length = 0;
            }
            length++;
        }
        runs.add(length);
        runs.add(current);
        return new CapturedRegion(from, size, palette, runs.stream().mapToInt(Integer::intValue).toArray());
    }

    /** From the bottom up. */
    private static BlockPos position(BlockPos from, BlockPos size, int index) {
        int layer = size.getX() * size.getZ();
        return from.offset(index % size.getX(), index / layer, index % layer / size.getX());
    }

    private static BlockState parse(String text) {
        try {
            return BlockStateParser.parseForBlock(BuiltInRegistries.BLOCK.asLookup(), text, false).blockState();
        } catch (CommandSyntaxException e) {
            return Blocks.AIR.defaultBlockState();
        }
    }

    /**
     * The blocks, from the bottom up. Of doors and tall plants, only the lower halves. Checks everything again, because the item
     * could come from a command or a modified client.
     */
    public Map<BlockPos, BlockState> blocks() {
        if (blocks == null) {
            List<BlockState> cleaned = palette.stream().map(state -> CopiedBlocks.clean(state)
                    .filter(clean -> !CopiedBlocks.isTwoHigh(clean) || clean.getValue(BlockStateProperties.DOUBLE_BLOCK_HALF) == DoubleBlockHalf.LOWER)
                    .orElse(Blocks.AIR.defaultBlockState())).toList();
            Map<BlockPos, BlockState> unpacked = new LinkedHashMap<>();
            boolean valid = size.getX() > 0 && size.getY() > 0 && size.getZ() > 0
                    && (long) size.getX() * size.getY() * size.getZ() <= MAX_VOLUME;
            int index = 0;
            for (int i = 0; valid && i + 1 < runs.length; i += 2) {
                if (runs[i] < 0 || runs[i] > MAX_VOLUME - index || runs[i + 1] < 0 || runs[i + 1] >= cleaned.size()) {
                    break;
                }
                BlockState state = cleaned.get(runs[i + 1]);
                for (int end = index + runs[i]; index < end; index++) {
                    if (!state.isAir() && unpacked.size() < MAX_BLOCKS) {
                        unpacked.put(position(from, size, index), state);
                    }
                }
            }
            blocks = java.util.Collections.unmodifiableMap(unpacked);
        }
        return blocks;
    }

    @Override
    public boolean equals(Object other) {
        return this == other || other instanceof CapturedRegion region && from.equals(region.from) && size.equals(region.size)
                && Arrays.equals(runs, region.runs) && palette.equals(region.palette);
    }

    @Override
    public int hashCode() {
        return 31 * from.hashCode() + Arrays.hashCode(runs);
    }

    @Override
    public String toString() {
        return palette.stream().map(BlockStateParser::serialize).collect(Collectors.joining(", ", "CapturedRegion[", "]"));
    }
}
