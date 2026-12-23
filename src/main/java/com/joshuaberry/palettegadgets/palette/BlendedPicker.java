package com.joshuaberry.palettegadgets.palette;

import java.util.List;
import java.util.Optional;
import java.util.SplittableRandom;
import java.util.function.Function;

import net.minecraft.core.BlockPos;

/**
 * Picks from one of two palettes: first which palette, then a block from it by its weights.
 *
 * <p>The answer is always the same for the same position, so the blocks that are needed can be counted beforehand, and an
 * interrupted build can be finished without changing what is there. Without clumping it still looks purely random.
 */
public final class BlendedPicker {
    /** Not a block's name, so where the palettes change has nothing to do with where the blocks within them do. */
    private static final String BLEND_NOISE = "palettegadgets:blend";

    private BlendedPicker() {}

    /**
     * @param chanceOfSecond from 0 to 1
     * @param nameOf         as for {@link ClumpedPicker}
     */
    public static <T> Optional<T> pick(List<WeightedEntry<T>> first, List<WeightedEntry<T>> second, double chanceOfSecond,
            Function<T, String> nameOf, BlockPos pos, Clumping clumping) {
        if (clumping == Clumping.OFF) {
            // SplittableRandom scrambles its seed well, so neighbouring positions get unrelated numbers.
            SplittableRandom random = new SplittableRandom(pos.asLong());
            return WeightedPicker.pick(random.nextDouble() < chanceOfSecond ? second : first, random::nextInt);
        }
        // The noise is spread evenly from 0 to 1, so it is below the chance exactly as often as a random number would be.
        boolean useSecond = ClumpedPicker.noise(BLEND_NOISE, pos, clumping.scale()) < chanceOfSecond;
        return ClumpedPicker.pick(useSecond ? second : first, nameOf, pos, clumping.scale());
    }
}
