package com.joshuaberry.palettegadgets.palette;

import java.util.List;
import java.util.Optional;
import java.util.function.IntUnaryOperator;

/**
 * Picks one entry from a weighted list. Deliberately free of Minecraft classes, so it can be unit tested without
 * starting the game and reused by any tool.
 */
public final class WeightedPicker {
    private WeightedPicker() {}

    /**
     * @param roll given a bound, returns a number from 0 (inclusive) to the bound (exclusive).
     *             Pass {@code random::nextInt} for a random pick; a noise-based source would fit here too.
     * @return the picked value, or empty if there is nothing with a positive weight
     */
    public static <T> Optional<T> pick(List<WeightedEntry<T>> entries, IntUnaryOperator roll) {
        int total = 0;
        for (WeightedEntry<T> entry : entries) {
            total = Math.addExact(total, entry.weight());
        }
        if (total == 0) {
            return Optional.empty();
        }

        // Picture the entries laid end to end on a line of length "total": the roll is a point on that line.
        int remaining = roll.applyAsInt(total);
        if (remaining < 0 || remaining >= total) {
            throw new IllegalArgumentException("Roll " + remaining + " is outside 0.." + (total - 1));
        }
        for (WeightedEntry<T> entry : entries) {
            remaining -= entry.weight();
            if (remaining < 0) {
                return Optional.of(entry.value());
            }
        }
        throw new AssertionError("Unreachable: the roll is always less than the total weight");
    }
}
