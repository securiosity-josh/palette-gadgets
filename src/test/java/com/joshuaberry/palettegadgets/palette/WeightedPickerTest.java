package com.joshuaberry.palettegadgets.palette;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Random;

import org.junit.jupiter.api.Test;

class WeightedPickerTest {
    private static final List<WeightedEntry<String>> A48_B16 =
            List.of(new WeightedEntry<>("A", 48), new WeightedEntry<>("B", 16));

    /** Tries every possible roll once, which gives the exact odds with no randomness involved. */
    private static Map<String, Integer> countEveryRoll(List<WeightedEntry<String>> entries) {
        int total = entries.stream().mapToInt(WeightedEntry::weight).sum();
        Map<String, Integer> counts = new HashMap<>();
        for (int i = 0; i < total; i++) {
            int roll = i;
            counts.merge(WeightedPicker.pick(entries, bound -> roll).orElseThrow(), 1, Integer::sum);
        }
        return counts;
    }

    @Test
    void oddsMatchStackSizesExactly() {
        assertEquals(Map.of("A", 48, "B", 16), countEveryRoll(A48_B16));
    }

    @Test
    void randomPicksComeOutNearThreeQuarters() {
        Random random = new Random(12345); // fixed seed, so the result is always the same
        int picks = 100_000;
        int a = 0;
        for (int i = 0; i < picks; i++) {
            if (WeightedPicker.pick(A48_B16, random::nextInt).orElseThrow().equals("A")) {
                a++;
            }
        }
        assertEquals(0.75, a / (double) picks, 0.01);
    }

    @Test
    void rollBoundIsTheTotalWeight() {
        List<Integer> bounds = new ArrayList<>();
        WeightedPicker.pick(A48_B16, bound -> {
            bounds.add(bound);
            return 0;
        });
        assertEquals(List.of(64), bounds);
    }

    @Test
    void sameBlockInTwoSlotsAddsUp() {
        assertEquals(Map.of("A", 40, "B", 10), countEveryRoll(List.of(
                new WeightedEntry<>("A", 30), new WeightedEntry<>("B", 10), new WeightedEntry<>("A", 10))));
    }

    @Test
    void zeroWeightIsNeverPicked() {
        assertEquals(Map.of("B", 5), countEveryRoll(List.of(
                new WeightedEntry<>("A", 0), new WeightedEntry<>("B", 5), new WeightedEntry<>("C", 0))));
    }

    @Test
    void nothingToPickGivesEmpty() {
        assertEquals(Optional.empty(), WeightedPicker.pick(List.of(), bound -> 0));
        assertEquals(Optional.empty(), WeightedPicker.pick(List.of(new WeightedEntry<>("A", 0)), bound -> 0));
    }

    @Test
    void rejectsBadInput() {
        assertThrows(IllegalArgumentException.class, () -> new WeightedEntry<>("A", -1));
        assertThrows(IllegalArgumentException.class, () -> WeightedPicker.pick(A48_B16, bound -> bound));
    }
}
