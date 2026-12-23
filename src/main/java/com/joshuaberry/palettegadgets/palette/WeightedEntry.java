package com.joshuaberry.palettegadgets.palette;

/**
 * A value and its relative chance of being picked. An entry with weight 48 is three times as likely as one with
 * weight 16. Entries with weight 0 are never picked.
 */
public record WeightedEntry<T>(T value, int weight) {
    public WeightedEntry {
        if (weight < 0) {
            throw new IllegalArgumentException("Weight must not be negative: " + weight);
        }
    }
}
