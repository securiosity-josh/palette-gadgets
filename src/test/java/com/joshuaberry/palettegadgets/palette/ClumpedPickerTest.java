package com.joshuaberry.palettegadgets.palette;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;

import org.junit.jupiter.api.Test;

import net.minecraft.core.BlockPos;

class ClumpedPickerTest {
    private static final List<Clumping> SETTINGS = List.of(Clumping.LOW, Clumping.MEDIUM, Clumping.HIGH);
    private static final List<WeightedEntry<String>> A48_B16 = entries(48, 16);

    private static List<WeightedEntry<String>> entries(int... weights) {
        String[] names = {"minecraft:stone", "minecraft:andesite", "minecraft:gravel", "minecraft:tuff"};
        List<WeightedEntry<String>> entries = new java.util.ArrayList<>();
        for (int i = 0; i < weights.length; i++) {
            entries.add(new WeightedEntry<>(names[i], weights[i]));
        }
        return entries;
    }

    private static String pick(List<WeightedEntry<String>> entries, BlockPos pos, Clumping clumping) {
        return ClumpedPicker.pick(entries, Function.identity(), pos, clumping.scale()).orElseThrow();
    }

    /**
     * 250,000 positions each on a floor and a wall. They are spaced out to cover many patches: neighbouring blocks tell
     * you little, because they are usually in the same patch.
     */
    @Test
    void proportionsMatchTheWeights() {
        for (List<WeightedEntry<String>> entries : List.of(A48_B16, entries(1, 1), entries(10, 5, 1), entries(64, 32, 16, 8))) {
            int total = entries.stream().mapToInt(WeightedEntry::weight).sum();
            for (Clumping clumping : SETTINGS) {
                for (boolean wall : new boolean[] {false, true}) {
                    Map<String, Integer> counts = new HashMap<>();
                    int side = 500;
                    for (int i = 0; i < side; i++) {
                        for (int j = 0; j < side; j++) {
                            int a = (i - side / 2) * 13;
                            int b = (j - side / 2) * 13;
                            counts.merge(pick(entries, wall ? new BlockPos(a, b, 7) : new BlockPos(a, 64, b), clumping), 1, Integer::sum);
                        }
                    }
                    for (WeightedEntry<String> entry : entries) {
                        assertEquals(entry.weight() / (double) total, counts.getOrDefault(entry.value(), 0) / (double) (side * side),
                                0.015, entry + " of " + entries + ", " + clumping + (wall ? " wall" : " floor"));
                    }
                }
            }
        }
    }

    /** How often two touching blocks are the same. Without clumping it would be 0.75² + 0.25² = 62.5%. */
    private static double sameAsNeighbour(Clumping clumping) {
        int same = 0;
        int side = 400;
        for (int x = 0; x < side; x++) {
            for (int z = 0; z < side; z++) {
                BlockPos pos = new BlockPos(x * 5, 64, z * 5);
                if (pick(A48_B16, pos, clumping).equals(pick(A48_B16, pos.east(), clumping))) {
                    same++;
                }
            }
        }
        return same / (double) (side * side);
    }

    @Test
    void higherSettingsMakeBiggerPatches() {
        double low = sameAsNeighbour(Clumping.LOW);
        double medium = sameAsNeighbour(Clumping.MEDIUM);
        double high = sameAsNeighbour(Clumping.HIGH);
        String found = low + ", " + medium + ", " + high;
        assertTrue(low > 0.7 && medium > low + 0.03 && high > medium + 0.03, found);
    }

    @Test
    void hotbarOrderAndSplitStacksDoNotMatter() {
        List<WeightedEntry<String>> shuffled = List.of(new WeightedEntry<>("minecraft:andesite", 10),
                new WeightedEntry<>("minecraft:stone", 48), new WeightedEntry<>("minecraft:andesite", 6));
        for (BlockPos pos : BlockPos.betweenClosed(-20, 60, -20, 20, 64, 20)) {
            assertEquals(pick(A48_B16, pos, Clumping.MEDIUM), pick(shuffled, pos, Clumping.MEDIUM));
        }
    }

    @Test
    void nothingToPickGivesEmpty() {
        assertEquals(Optional.empty(), ClumpedPicker.pick(List.<WeightedEntry<String>>of(), Function.identity(), BlockPos.ZERO, 4));
        assertEquals(Optional.empty(), ClumpedPicker.pick(entries(0), Function.identity(), BlockPos.ZERO, 4));
    }
}
