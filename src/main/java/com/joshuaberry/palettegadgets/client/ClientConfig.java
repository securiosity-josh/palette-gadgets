package com.joshuaberry.palettegadgets.client;

import net.neoforged.neoforge.common.ModConfigSpec;

/**
 * Each player's own preferences, in config/palettegadgets-client.toml. This is a CLIENT config, so unlike the settings in
 * {@code Config} it never comes from the server and only affects what this player sees.
 */
final class ClientConfig {
    private static final ModConfigSpec.Builder BUILDER = new ModConfigSpec.Builder();

    private static final ModConfigSpec.BooleanValue PREVIEW = BUILDER
            .comment("Whether to show see-through blocks where a gadget is about to put them. Also in the gadget menu")
            .define("preview", true);
    private static final ModConfigSpec.DoubleValue PREVIEW_OPACITY = BUILDER
            .comment("How solid the preview looks. Lower is more see-through")
            .defineInRange("previewOpacity", 0.7, 0.2, 1);

    static final ModConfigSpec SPEC = BUILDER.build();

    private ClientConfig() {}

    static boolean preview() {
        return PREVIEW.get();
    }

    static void setPreview(boolean on) {
        PREVIEW.set(on);
        SPEC.save(); // writes the file, so it is remembered next time
    }

    static float previewOpacity() {
        return PREVIEW_OPACITY.get().floatValue();
    }
}
