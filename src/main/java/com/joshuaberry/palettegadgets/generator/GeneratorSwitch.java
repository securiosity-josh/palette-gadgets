package com.joshuaberry.palettegadgets.generator;

import java.util.List;
import java.util.function.Predicate;

import com.joshuaberry.palettegadgets.PaletteGadgets;
import com.mojang.serialization.MapCodec;

import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.common.ModConfigSpec;
import net.neoforged.neoforge.common.conditions.ICondition;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

/**
 * Decides whether players can get the Coal Generator. By default it steps aside when another mod already has
 * generators. Only the recipe and the creative tab entry go away; the block always exists, because removing it would
 * delete the generators already placed in a world.
 *
 * <p>These settings are in config/palettegadgets-common.toml, separate from the rest. Recipes are loaded before SERVER
 * configs, so they couldn't be read in time there.
 */
public final class GeneratorSwitch {
    public enum Mode { AUTO, ALWAYS, NEVER }

    /** Mods for 1.21.1 or nearby versions that have their own FE generators. Ids that aren't installed do no harm. */
    private static final List<String> KNOWN_MODS = List.of("actuallyadditions", "createaddition", "enderio", "immersiveengineering",
            "industrialforegoing", "justdirethings", "mekanismgenerators", "oritech", "powah", "thermal_expansion");

    private static final ModConfigSpec.Builder BUILDER = new ModConfigSpec.Builder();
    private static final ModConfigSpec.EnumValue<Mode> MODE = BUILDER
            .comment("Whether the Coal Generator can be crafted.",
                    "AUTO: only if none of the mods in generatorMods is installed")
            .defineEnum("coalGenerator", Mode.AUTO);
    private static final ModConfigSpec.ConfigValue<List<? extends String>> MODS = BUILDER
            .comment("The ids of mods that have their own generators")
            .defineListAllowEmpty("generatorMods", KNOWN_MODS, () -> "", id -> id instanceof String);
    public static final ModConfigSpec SPEC = BUILDER.build();

    private GeneratorSwitch() {}

    public static boolean isEnabled() {
        return isEnabled(MODE.get(), MODS.get(), ModList.get()::isLoaded);
    }

    static boolean isEnabled(Mode mode, List<? extends String> generatorMods, Predicate<String> isInstalled) {
        return switch (mode) {
            case ALWAYS -> true;
            case NEVER -> false;
            case AUTO -> generatorMods.stream().noneMatch(isInstalled);
        };
    }

    /**
     * NeoForge: data files can list conditions, and are skipped when one fails. The generator's recipe and its recipe
     * book unlock use this one, as {@code "neoforge:conditions": [{"type": "palettegadgets:coal_generator_enabled"}]}.
     */
    public record Condition() implements ICondition {
        private static final MapCodec<Condition> CODEC = MapCodec.unit(new Condition()); // it has no settings of its own

        @Override
        public boolean test(IContext context) {
            return isEnabled();
        }

        @Override
        public MapCodec<? extends ICondition> codec() {
            return CODEC;
        }
    }

    public static void register(IEventBus modEventBus) {
        DeferredRegister<MapCodec<? extends ICondition>> conditions =
                DeferredRegister.create(NeoForgeRegistries.Keys.CONDITION_CODECS, PaletteGadgets.MOD_ID);
        conditions.register("coal_generator_enabled", () -> Condition.CODEC);
        conditions.register(modEventBus);
    }
}
