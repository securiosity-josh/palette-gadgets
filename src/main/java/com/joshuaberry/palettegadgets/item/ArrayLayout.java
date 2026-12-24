package com.joshuaberry.palettegadgets.item;

import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import com.joshuaberry.palettegadgets.area.PolarCopy;
import com.joshuaberry.palettegadgets.placement.CopiedBlocks;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.BoundingBox;

/**
 * Where all the copies of a polar array go, before looking at what is in the world there.
 *
 * @param blocks the block for each position, copy by copy. The upper halves of doors and tall plants are not included
 * @param bounds the box around all of it, or empty if there are no blocks
 */
public record ArrayLayout(Map<BlockPos, BlockState> blocks, Optional<BoundingBox> bounds) {
    /** What a layout depends on. */
    private record Key(CapturedRegion region, BlockPos center, int copies, int startAngle, boolean originalCounts, int wallRadius) {}

    private record Cached(Key key, ArrayLayout layout) {}

    /** The preview asks for the same one many times. It doesn't matter if the client and server sometimes replace each other's. */
    private static volatile Cached cached;

    static ArrayLayout of(CapturedRegion region, BlockPos center, ArraySettings settings) {
        Key key = new Key(region, center, settings.copies(), settings.turn(), settings.originalCounts(), settings.wallRadius());
        Cached last = cached;
        if (last == null || !last.key.equals(key)) {
            last = new Cached(key, build(key));
            cached = last;
        }
        return last.layout;
    }

    private static ArrayLayout build(Key key) {
        Map<BlockPos, BlockState> source = key.region.blocks();
        List<BlockPos> positions = List.copyOf(source.keySet());
        Map<BlockPos, BlockState> blocks = new LinkedHashMap<>();
        Set<BlockPos> taken = new HashSet<>();
        if (key.originalCounts) { // it stays as it is, even if a copy overlaps it
            source.forEach((pos, state) -> take(taken, pos.offset(key.center), state));
        }
        // Where copies overlap, near the center, the first one wins.
        for (int i = key.originalCounts ? 1 : 0; i < key.copies; i++) {
            PolarCopy copy = PolarCopy.of(i, key.copies, key.startAngle);
            Rotation rotation = Rotation.values()[copy.facing()]; // none, 90, 180 and 270 degrees clockwise, in that order
            copy.place(positions, pos -> CopiedBlocks.isSolid(source.get(pos)), key.wallRadius).forEach((to, from) -> {
                BlockPos pos = to.offset(key.center);
                BlockState state = source.get(from).rotate(rotation);
                if (!taken.contains(pos) && !(CopiedBlocks.isTwoHigh(state) && taken.contains(pos.above()))) {
                    take(taken, pos, state);
                    blocks.put(pos, state);
                }
            });
        }
        return new ArrayLayout(blocks, BoundingBox.encapsulatingPositions(taken));
    }

    private static void take(Set<BlockPos> taken, BlockPos pos, BlockState state) {
        taken.add(pos);
        if (CopiedBlocks.isTwoHigh(state)) {
            taken.add(pos.above());
        }
    }
}
