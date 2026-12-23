package com.joshuaberry.palettegadgets;

import net.neoforged.neoforge.common.ModConfigSpec;

/**
 * Settings that server owners and modpack makers can change, in config/palettegadgets-server.toml. A copy in a world's
 * serverconfig folder overrides it for that world. This is a SERVER config, which means NeoForge sends the server's
 * values to clients, so both sides always agree.
 */
public final class Config {
    private static final ModConfigSpec.Builder BUILDER = new ModConfigSpec.Builder();

    private static final ModConfigSpec.IntValue TOOL_CAPACITY = BUILDER
            .comment("How much FE each tool can hold")
            .defineInRange("toolCapacity", 200_000, 1, Integer.MAX_VALUE);
    private static final ModConfigSpec.IntValue EXCHANGE_COST = BUILDER
            .comment("FE used per block exchanged. 0 makes it free")
            .defineInRange("exchangeCost", 100, 0, Integer.MAX_VALUE);
    private static final ModConfigSpec.IntValue BUILD_COST = BUILDER
            .comment("FE used per block placed. 0 makes it free")
            .defineInRange("buildCost", 50, 0, Integer.MAX_VALUE);
    private static final ModConfigSpec.IntValue TOOL_RANGE = BUILDER
            .comment("How far away the tools work, in blocks")
            .defineInRange("toolRange", 32, 1, 64);
    private static final ModConfigSpec.IntValue EXCHANGE_TICKS = BUILDER
            .comment("The longest an exchange may take, in ticks (20 per second). Small areas are faster. 1 makes it instant")
            .defineInRange("exchangeTicks", 20, 1, 200);
    // These two replaced "buildTicks". The new names matter: a value saved in someone's config file beats a new default.
    private static final ModConfigSpec.IntValue BUILD_TICKS_PER_WIDTH = BUILDER
            .comment("How slowly builds spread out, in ticks (20 per second) for each block of a square's width.",
                    "At 8, a 5x5 takes 40 ticks. Higher is slower, 0 makes it instant")
            .defineInRange("buildTicksPerWidth", 8, 0, 100);
    private static final ModConfigSpec.IntValue MAX_BUILD_TICKS = BUILDER
            .comment("The longest a build may take, in ticks. Big rings and gradients can take longer, because of shapeBlocksPerTick")
            .defineInRange("maxBuildTicks", 100, 1, 1200);
    private static final ModConfigSpec.IntValue SHAPE_BLOCKS_PER_TICK = BUILDER
            .comment("The most blocks the Ring Gadget and Gradient Gadget may change per tick. Lower is easier on the server, but slower")
            .defineInRange("shapeBlocksPerTick", 32, 1, 4096);
    private static final ModConfigSpec.IntValue SHAPE_MAX_BLOCKS = BUILDER
            .comment("The most blocks the Ring Gadget and Gradient Gadget may change with one click")
            .defineInRange("shapeMaxBlocks", 10_000, 1, 200_000);
    private static final ModConfigSpec.IntValue GENERATOR_OUTPUT = BUILDER
            .comment("FE the Coal Generator makes per tick. Coal burns for 1600 ticks")
            .defineInRange("generatorOutput", 80, 1, 100_000);

    static final ModConfigSpec SPEC = BUILDER.build();

    private Config() {}

    public static int toolCapacity() {
        return get(TOOL_CAPACITY);
    }

    public static int exchangeCost() {
        return get(EXCHANGE_COST);
    }

    public static int buildCost() {
        return get(BUILD_COST);
    }

    public static int toolRange() {
        return get(TOOL_RANGE);
    }

    public static int exchangeTicks() {
        return get(EXCHANGE_TICKS);
    }

    public static int buildTicksPerWidth() {
        return get(BUILD_TICKS_PER_WIDTH);
    }

    public static int maxBuildTicks() {
        return get(MAX_BUILD_TICKS);
    }

    public static int shapeBlocksPerTick() {
        return get(SHAPE_BLOCKS_PER_TICK);
    }

    public static int shapeMaxBlocks() {
        return get(SHAPE_MAX_BLOCKS);
    }

    public static int generatorOutput() {
        return get(GENERATOR_OUTPUT);
    }

    /** Server configs only exist while in a world. Other mods may ask about our items before that, so don't crash. */
    private static int get(ModConfigSpec.IntValue value) {
        return SPEC.isLoaded() ? value.get() : value.getDefault();
    }
}
