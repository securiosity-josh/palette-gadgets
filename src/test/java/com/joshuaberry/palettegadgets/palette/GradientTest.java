package com.joshuaberry.palettegadgets.palette;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Optional;
import java.util.function.Function;

import org.junit.jupiter.api.Test;

import com.google.gson.JsonParser;
import com.joshuaberry.palettegadgets.area.FadeDirection;
import com.joshuaberry.palettegadgets.area.Gradient;
import com.joshuaberry.palettegadgets.item.GradientPoints;
import com.joshuaberry.palettegadgets.item.GradientSettings;

import com.mojang.serialization.JsonOps;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;

/** Checks the whole choice: how far along, which palette, and which block from it. */
class GradientTest {
    /** The same as Level.OVERWORLD, but the Level class only loads inside the game. */
    private static final ResourceKey<Level> OVERWORLD = ResourceKey.create(Registries.DIMENSION, Identifier.withDefaultNamespace("overworld"));
    private static final List<WeightedEntry<String>> A = List.of(new WeightedEntry<>("a1", 48), new WeightedEntry<>("a2", 16));
    private static final List<WeightedEntry<String>> B = List.of(new WeightedEntry<>("b1", 10), new WeightedEntry<>("b2", 30));
    private static final int STEPS = 20;

    private static String pick(Gradient gradient, BlockPos pos, Clumping clumping) {
        return BlendedPicker.pick(A, B, gradient.chanceOfSecond(pos), Function.identity(), pos, clumping).orElseThrow();
    }

    /** What the ramp should be, written differently from the real one: solid, then a straight line, then solid. */
    private static double expected(double progress, int widthPercent) {
        double fadeStart = 0.5 - widthPercent / 200.0;
        double fadeEnd = 0.5 + widthPercent / 200.0;
        return progress < fadeStart ? 0 : progress >= fadeEnd ? 1 : (progress - fadeStart) / (fadeEnd - fadeStart);
    }

    /** Counts how often each step along the way uses B. Positions are spread out far to the side, to cover many patches. */
    private static void checkLinear(BlockPos start, BlockPos end, BlockPos side1, BlockPos side2, int width, Clumping clumping) {
        Gradient gradient = new Gradient(false, start, end, width);
        int sum = 0;
        double expectedSum = 0;
        int samples = 0;
        int a1 = 0;
        int b2 = 0;
        for (int step = 0; step <= STEPS; step++) {
            BlockPos middle = new BlockPos(start.getX() + (end.getX() - start.getX()) * step / STEPS,
                    start.getY() + (end.getY() - start.getY()) * step / STEPS, start.getZ() + (end.getZ() - start.getZ()) * step / STEPS);
            int second = 0;
            int side = 110;
            for (int i = -side; i < side; i++) {
                for (int j = -side; j < side; j++) {
                    BlockPos pos = middle.offset(side1.multiply(i * 23)).offset(side2.multiply(j * 23));
                    String picked = pick(gradient, pos, clumping);
                    second += picked.startsWith("b") ? 1 : 0;
                    a1 += picked.equals("a1") ? 1 : 0;
                    b2 += picked.equals("b2") ? 1 : 0;
                }
            }
            int count = 4 * side * side;
            double wanted = expected((double) step / STEPS, width);
            // Clumped samples are less independent of each other, so they vary a little more.
            assertEquals(wanted, second / (double) count, clumping == Clumping.OFF ? 0.01 : 0.02,
                    gradient + ", " + clumping + ", step " + step);
            sum += second;
            expectedSum += wanted * count;
            samples += count;
        }
        assertEquals(expectedSum / samples, sum / (double) samples, 0.01, "Overall, " + gradient + ", " + clumping);
        assertEquals(0.75, a1 / (double) (samples - sum), 0.015, "Weights in A, " + clumping);
        assertEquals(0.75, b2 / (double) sum, 0.015, "Weights in B, " + clumping);
    }

    @Test
    void linearFollowsTheRampOnEveryAxis() {
        BlockPos x = new BlockPos(1, 0, 0);
        BlockPos z = new BlockPos(0, 0, 1);
        BlockPos y = new BlockPos(0, 1, 0);
        for (Clumping clumping : List.of(Clumping.OFF, Clumping.MEDIUM)) {
            checkLinear(new BlockPos(-20, 64, 5), new BlockPos(40, 64, 5), z, y, 100, clumping);
            checkLinear(new BlockPos(3, 100, 5), new BlockPos(3, 40, 5), x, z, 100, clumping); // straight down
        }
    }

    @Test
    void blendWidthLeavesSolidEnds() {
        for (int width : new int[] {0, 50}) {
            checkLinear(new BlockPos(0, 0, 0), new BlockPos(0, 60, 0), new BlockPos(1, 0, 0), new BlockPos(0, 0, 1), width, Clumping.OFF);
        }
        checkLinear(new BlockPos(0, 0, 0), new BlockPos(0, 60, 0), new BlockPos(1, 0, 0), new BlockPos(0, 0, 1), 50, Clumping.LOW);
    }

    @Test
    void diagonalGoesByTheDirectionOnly() {
        Gradient gradient = new Gradient(false, BlockPos.ZERO, new BlockPos(10, 10, 0), 100);
        assertEquals(0, gradient.chanceOfSecond(BlockPos.ZERO));
        assertEquals(1, gradient.chanceOfSecond(new BlockPos(10, 10, 0)));
        assertEquals(0.5, gradient.chanceOfSecond(new BlockPos(10, 0, 0)), 1e-9);
        assertEquals(0.5, gradient.chanceOfSecond(new BlockPos(0, 10, 77)), 1e-9);
        assertEquals(0, gradient.chanceOfSecond(new BlockPos(-50, 0, 0)));
        assertEquals(1, gradient.chanceOfSecond(new BlockPos(50, 50, 0)));
    }

    /** One huge disc, split into rings that should each have their own share. */
    @Test
    void radialFollowsTheRamp() {
        int radius = 600;
        for (Clumping clumping : Clumping.values()) {
            for (int width : new int[] {100, 40}) {
                Gradient gradient = new Gradient(true, new BlockPos(100, 64, -50), new BlockPos(100 + radius, 64, -50), width);
                int[] second = new int[STEPS];
                int[] count = new int[STEPS];
                double[] wanted = new double[STEPS];
                for (int x = -radius; x <= radius; x += 2) {
                    for (int z = -radius; z <= radius; z += 2) {
                        double distance = Math.hypot(x, z) / radius;
                        if (distance >= 1) {
                            continue;
                        }
                        int ring = (int) (distance * STEPS);
                        second[ring] += pick(gradient, gradient.start().offset(x, 0, z), clumping).startsWith("b") ? 1 : 0;
                        wanted[ring] += expected(distance, width);
                        count[ring]++;
                    }
                }
                double difference = 0;
                int total = 0;
                for (int ring = 0; ring < STEPS; ring++) {
                    difference += second[ring] - wanted[ring];
                    total += count[ring];
                    // The innermost rings are small, and with big patches hold only a few of them.
                    if (ring >= STEPS / 4) {
                        double tolerance = clumping == Clumping.OFF ? 0.02 : 0.01 * clumping.scale();
                        assertEquals(wanted[ring] / count[ring], second[ring] / (double) count[ring], tolerance,
                                gradient + ", " + clumping + ", ring " + ring);
                    }
                }
                assertEquals(0, difference / total, clumping == Clumping.HIGH ? 0.03 : 0.015, "Overall, " + gradient + ", " + clumping);
            }
        }
    }

    @Test
    void clumpingMakesPatches() {
        Gradient gradient = new Gradient(false, BlockPos.ZERO, new BlockPos(400, 0, 0), 100);
        int[] same = new int[Clumping.values().length];
        for (Clumping clumping : Clumping.values()) {
            for (int x = 100; x < 300; x++) {
                for (int z = 0; z < 200; z++) {
                    BlockPos pos = new BlockPos(x, 0, z * 5);
                    if (pick(gradient, pos, clumping).charAt(0) == pick(gradient, pos.south(), clumping).charAt(0)) {
                        same[clumping.ordinal()]++;
                    }
                }
            }
        }
        for (int i = 1; i < same.length; i++) {
            assertTrue(same[i] > same[i - 1] + 1000, "Not more alike: " + same[i - 1] + ", " + same[i]);
        }
    }

    @Test
    void theSamePositionAlwaysGetsTheSameBlock() {
        Gradient gradient = new Gradient(false, BlockPos.ZERO, new BlockPos(30, 0, 0), 100);
        for (Clumping clumping : Clumping.values()) {
            for (BlockPos pos : BlockPos.betweenClosed(0, 0, 0, 30, 5, 30)) {
                assertEquals(pick(gradient, pos, clumping), pick(gradient, pos, clumping));
            }
        }
    }

    @Test
    void directionComesFromTheCornersUnlessSet() {
        BlockPos first = new BlockPos(10, 5, 0);
        BlockPos second = new BlockPos(0, 5, 20);
        GradientSettings linear = GradientSettings.DEFAULT;
        GradientSettings radial = linear.withDirection(FadeDirection.RADIAL);
        GradientPoints points = GradientPoints.none(OVERWORLD).withNextCorner(first);
        assertEquals(Optional.empty(), points.gradient(linear));

        points = points.withNextCorner(second);
        assertEquals(new Gradient(false, first, second, 100), points.gradient(linear).orElseThrow());
        assertEquals(new BlockPos(5, 5, 10), points.gradient(radial).orElseThrow().start());

        GradientPoints set = points.withNextEnd(second).withNextEnd(first).withCenter(first);
        assertEquals(new Gradient(false, second, first, 100), set.gradient(linear).orElseThrow());
        assertEquals(new Gradient(true, first, second, 100), set.gradient(radial).orElseThrow()); // second is furthest away

        assertEquals(GradientPoints.none(OVERWORLD).withNextCorner(second), set.withNextCorner(second));
    }

    @Test
    void verticalGoesStraightUpWhicheverCornersAreClicked() {
        GradientSettings vertical = GradientSettings.DEFAULT.withDirection(FadeDirection.VERTICAL);
        BlockPos topLeft = new BlockPos(0, 20, 7);
        BlockPos bottomRight = new BlockPos(30, 6, 7);
        for (GradientPoints points : List.of(GradientPoints.none(OVERWORLD).withNextCorner(topLeft).withNextCorner(bottomRight),
                GradientPoints.none(OVERWORLD).withNextCorner(bottomRight).withNextCorner(topLeft))) {
            Gradient gradient = points.gradient(vertical).orElseThrow();
            for (int y = 6; y <= 20; y++) {
                for (int x = 0; x <= 30; x++) {
                    assertEquals((y - 6) / 14.0, gradient.chanceOfSecond(new BlockPos(x, y, 7)), 1e-9);
                }
            }
            // Upside down, with an end that is not exactly below the start.
            Gradient down = points.withNextEnd(topLeft).withNextEnd(bottomRight).gradient(vertical).orElseThrow();
            assertEquals(0, down.chanceOfSecond(new BlockPos(30, 20, 7)));
            assertEquals(1, down.chanceOfSecond(new BlockPos(0, 6, 7)));
        }
    }

    /** Tools made before the vertical direction existed. Failing to read one would make the whole item disappear. */
    @Test
    void readsOlderSettings() {
        for (boolean radial : new boolean[] {false, true}) {
            var old = JsonParser.parseString("{radial:" + radial + ",blend_width:70,exchange:true,set_direction:true,palette_a:\"A\",palette_b:\"B\"}");
            GradientSettings settings = GradientSettings.CODEC.parse(JsonOps.INSTANCE, old).getOrThrow();
            assertEquals(new GradientSettings(radial ? FadeDirection.RADIAL : FadeDirection.LINEAR, 70, true, true, "A", "B"), settings);
        }
        for (FadeDirection direction : FadeDirection.values()) {
            GradientSettings settings = GradientSettings.DEFAULT.withDirection(direction);
            var saved = GradientSettings.CODEC.encodeStart(JsonOps.INSTANCE, settings).getOrThrow();
            assertEquals(settings, GradientSettings.CODEC.parse(JsonOps.INSTANCE, saved).getOrThrow());
        }
    }

    @Test
    void savedPalettesAreFoundByName() {
        LockedPalette palette = new LockedPalette(List.of());
        SavedPalettes saved = SavedPalettes.EMPTY;
        for (int i = 0; i < SavedPalettes.MAX_PALETTES; i++) {
            saved = saved.with("Palette " + i, palette).orElseThrow();
        }
        assertEquals(Optional.empty(), saved.with("One more", palette));
        assertEquals(SavedPalettes.MAX_PALETTES, saved.with("Palette 3", palette).orElseThrow().names().size());
        assertEquals(Optional.empty(), saved.without("Palette 3").find("Palette 3"));
        assertEquals("Walls", SavedPalettes.cleanName("  Walls "));
        assertEquals("", SavedPalettes.cleanName("   "));
        assertEquals(SavedPalettes.MAX_NAME_LENGTH, SavedPalettes.cleanName("x".repeat(100)).length());
    }
}
