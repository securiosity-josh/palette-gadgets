package com.joshuaberry.palettegadgets.generator;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.Test;

import com.joshuaberry.palettegadgets.generator.GeneratorSwitch.Mode;

class GeneratorSwitchTest {
    private static final List<String> GENERATOR_MODS = List.of("powah", "enderio");

    @Test
    void autoStepsAsideForOtherGenerators() {
        assertTrue(GeneratorSwitch.isEnabled(Mode.AUTO, GENERATOR_MODS, Set.of("jei")::contains));
        assertFalse(GeneratorSwitch.isEnabled(Mode.AUTO, GENERATOR_MODS, Set.of("jei", "enderio")::contains));
    }

    @Test
    void theOtherModesIgnoreInstalledMods() {
        assertTrue(GeneratorSwitch.isEnabled(Mode.ALWAYS, GENERATOR_MODS, Set.of("powah")::contains));
        assertFalse(GeneratorSwitch.isEnabled(Mode.NEVER, GENERATOR_MODS, Set.of("jei")::contains));
    }
}
