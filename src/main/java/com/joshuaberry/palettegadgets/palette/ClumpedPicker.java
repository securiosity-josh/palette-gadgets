package com.joshuaberry.palettegadgets.palette;

import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;

import org.joml.Quaterniond;
import org.joml.Vector3d;

import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.levelgen.XoroshiroRandomSource;
import net.minecraft.world.level.levelgen.synth.SimplexNoise;

/**
 * Picks from a weighted list like {@link WeightedPicker}, but so that the same blocks gather into patches.
 *
 * <p>The choice depends only on the position, the block names and the weights, never on chance or on earlier clicks. That
 * is what makes separate clicks join up.
 *
 * <p>How it works: every block has its own noise field, which gives a smoothly changing number from 0 to 1 at each
 * position. The block with the best score there wins. With plain random numbers, scoring by {@code -ln(number) / weight}
 * and taking the lowest makes each block win exactly in proportion to its weight. That only relies on the numbers being
 * spread evenly, so it also works for noise, once the noise has been evened out. Because neighbouring positions have
 * similar numbers, they usually have the same winner.
 *
 * <p>The simpler way, one noise field cut into bands, would always put the blocks in the same order: the first and third
 * could never touch without some of the second between them.
 */
public final class ClumpedPicker {
    private static final Map<String, Field> FIELDS = new ConcurrentHashMap<>();

    private ClumpedPicker() {}

    /**
     * @param nameOf a name for each value that is always the same, such as a block id. Entries that share a name count as one
     * @param scale  roughly how wide the patches are, in blocks
     * @return the picked value, or empty if there is nothing with a positive weight
     */
    public static <T> Optional<T> pick(List<WeightedEntry<T>> entries, Function<T, String> nameOf, BlockPos pos, int scale) {
        // The same block in two slots has the same noise, so the weights must be added up before comparing.
        Map<String, WeightedEntry<T>> merged = new LinkedHashMap<>();
        for (WeightedEntry<T> entry : entries) {
            if (entry.weight() > 0) {
                merged.merge(nameOf.apply(entry.value()), entry,
                        (a, b) -> new WeightedEntry<>(a.value(), Math.addExact(a.weight(), b.weight())));
            }
        }

        T best = null;
        double bestScore = Double.POSITIVE_INFINITY;
        for (Map.Entry<String, WeightedEntry<T>> entry : merged.entrySet()) {
            double number = noise(entry.getKey(), pos, scale);
            double score = -Math.log(number) / entry.getValue().weight();
            if (score < bestScore) {
                bestScore = score;
                best = entry.getValue().value();
            }
        }
        return Optional.ofNullable(best);
    }

    /**
     * A number between 0 and 1 that changes smoothly from block to block. Over a large area all numbers are equally common, so it
     * can take the place of a random number.
     *
     * @param name each name has its own, unrelated noise
     */
    public static double noise(String name, BlockPos pos, int scale) {
        return FIELDS.computeIfAbsent(name, Field::new).at(pos, scale);
    }

    /** The noise belonging to one block. The same name always gives the same noise, in every world. */
    private static final class Field {
        private final SimplexNoise noise;
        private final Quaterniond rotation;

        Field(String name) {
            RandomSource random = new XoroshiroRandomSource(name.hashCode());
            noise = new SimplexNoise(random);
            // Simplex noise is built on a grid. Turning it at a random angle stops floors and walls from lining up with
            // that grid, which would change the proportions from one height to the next.
            rotation = new Quaterniond(random.nextGaussian(), random.nextGaussian(), random.nextGaussian(), random.nextGaussian())
                    .normalize();
        }

        double at(BlockPos pos, int scale) {
            Vector3d point = rotation.transform(new Vector3d(pos.getX(), pos.getY(), pos.getZ())).div(scale);
            // The 3D version of getValue doesn't add the noise's own random offset, so do it here. Without it, all fields
            // would be 0 at the world's origin.
            return Evener.toEven(noise.getValue(point.x + noise.xo, point.y + noise.yo, point.z + noise.zo));
        }
    }

    /**
     * Noise values bunch up around 0. This spreads them evenly from 0 to 1, by looking up what share of all values is
     * lower. A separate class, so the table is only made when first needed.
     */
    private static final class Evener {
        private static final int SAMPLES = 1 << 17;
        private static final double[] SORTED = sample();

        private static double[] sample() {
            RandomSource random = new XoroshiroRandomSource(1); // any fixed seed: every noise field has the same spread
            SimplexNoise noise = new SimplexNoise(random);
            double[] values = new double[SAMPLES];
            for (int i = 0; i < SAMPLES; i++) {
                values[i] = noise.getValue(random.nextDouble() * 200, random.nextDouble() * 200, random.nextDouble() * 200);
            }
            Arrays.sort(values);
            return values;
        }

        /** Never exactly 0 or 1, which would break the logarithm or make ties. */
        static double toEven(double value) {
            int index = Arrays.binarySearch(SORTED, value);
            int lower = index >= 0 ? index : -index - 1; // how many samples are below the value
            return (lower + 0.5) / (SAMPLES + 1);
        }
    }
}
