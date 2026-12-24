package com.joshuaberry.palettegadgets.registry;

import com.joshuaberry.palettegadgets.PaletteGadgets;
import com.joshuaberry.palettegadgets.item.ArraySettings;
import com.joshuaberry.palettegadgets.item.CapturedRegion;
import com.joshuaberry.palettegadgets.item.GadgetSettings;
import com.joshuaberry.palettegadgets.item.GradientPoints;
import com.joshuaberry.palettegadgets.item.GradientSettings;
import com.joshuaberry.palettegadgets.item.RingSettings;
import com.joshuaberry.palettegadgets.palette.Clumping;
import com.joshuaberry.palettegadgets.palette.LockedPalette;
import com.joshuaberry.palettegadgets.palette.SavedPalettes;

import com.mojang.serialization.Codec;

import net.minecraft.core.GlobalPos;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.ExtraCodecs;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * Data components are typed values attached to an ItemStack. They replaced free-form item NBT in Minecraft 1.20.5.
 * Component values must be immutable, because copies of a stack share them; enums and records are safe choices.
 */
public final class ModDataComponents {
    public static final DeferredRegister.DataComponents COMPONENTS =
            DeferredRegister.createDataComponents(Registries.DATA_COMPONENT_TYPE, PaletteGadgets.MOD_ID);

    /** Side length of the area. The name dates from when there were a few fixed sizes; renaming it would lose old tools. */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<Integer>> AREA =
            COMPONENTS.registerComponentType("area_mode", builder -> builder
                    .persistent(GadgetSettings.AREA_CODEC) // saved with the item
                    .networkSynchronized(ByteBufCodecs.VAR_INT)); // sent to the client, which needs it for the menu

    /** Whether exchanging swaps every block, not only the clicked type. */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<Boolean>> FUZZY = flag("fuzzy");
    /** Whether exchanging only spreads through touching blocks. */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<Boolean>> CONNECTED = flag("connected");

    /** Whether to aim at the surface of water and lava. */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<Boolean>> FLUIDS = flag("fluids");
    /** Whether to mix blocks from the hotbar. When off, SELECTED_BLOCK is used instead. */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<Boolean>> RANDOM = flag("random");
    /** The block picked with shift + right-click. Kept while random mode is on, so it can be switched back. */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<ResourceLocation>> SELECTED_BLOCK =
            COMPONENTS.registerComponentType("selected_block", builder -> builder
                    .persistent(ResourceLocation.CODEC)
                    .networkSynchronized(ResourceLocation.STREAM_CODEC));
    /** How much a random mix gathers into patches. */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<Clumping>> CLUMPING =
            COMPONENTS.registerComponentType("clumping", builder -> builder
                    .persistent(Clumping.CODEC)
                    .networkSynchronized(Clumping.STREAM_CODEC));

    /** Size and action of the Ring Gadget. */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<RingSettings>> RING =
            COMPONENTS.registerComponentType("ring", builder -> builder
                    .persistent(RingSettings.CODEC)
                    .networkSynchronized(RingSettings.STREAM_CODEC));
    /** The center of the Ring Gadget's rings, including the dimension. Missing until the player sets it. */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<GlobalPos>> RING_CENTER =
            COMPONENTS.registerComponentType("ring_center", builder -> builder
                    .persistent(GlobalPos.CODEC)
                    .networkSynchronized(GlobalPos.STREAM_CODEC));

    /** Settings of the Gradient Gadget. */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<GradientSettings>> GRADIENT =
            COMPONENTS.registerComponentType("gradient", builder -> builder
                    .persistent(GradientSettings.CODEC)
                    .networkSynchronized(GradientSettings.STREAM_CODEC));
    /** The area and direction of the Gradient Gadget. */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<GradientPoints>> GRADIENT_POINTS =
            COMPONENTS.registerComponentType("gradient_points", builder -> builder
                    .persistent(GradientPoints.CODEC)
                    .networkSynchronized(GradientPoints.STREAM_CODEC));
    /** Palettes saved from the hotbar. Any tool can have these, though only the Gradient Gadget uses them so far. */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<SavedPalettes>> SAVED_PALETTES =
            COMPONENTS.registerComponentType("saved_palettes", builder -> builder
                    .persistent(SavedPalettes.CODEC)
                    .networkSynchronized(SavedPalettes.STREAM_CODEC));

    /** Settings of the Polar Array Gadget. Its corners are in GRADIENT_POINTS and its center in RING_CENTER. */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<ArraySettings>> ARRAY =
            COMPONENTS.registerComponentType("array", builder -> builder
                    .persistent(ArraySettings.CODEC)
                    .networkSynchronized(ArraySettings.STREAM_CODEC));
    /** The blocks the Polar Array Gadget copies. */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<CapturedRegion>> ARRAY_SOURCE =
            COMPONENTS.registerComponentType("array_source", builder -> builder
                    .persistent(CapturedRegion.CODEC)
                    .networkSynchronized(CapturedRegion.STREAM_CODEC));

    /** The FE stored in a tool. */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<Integer>> ENERGY =
            COMPONENTS.registerComponentType("energy", builder -> builder
                    .persistent(ExtraCodecs.NON_NEGATIVE_INT)
                    .networkSynchronized(ByteBufCodecs.VAR_INT));

    /**
     * Decides how the next click's random mix turns out, together with each position. The client needs it to show the same
     * blocks beforehand. Not saved with the item, because it changes after every click anyway.
     */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<Integer>> NEXT_ROLL =
            COMPONENTS.registerComponentType("next_roll", builder -> builder.networkSynchronized(ByteBufCodecs.INT));

    /** Only present while the tool's pattern is locked. */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<LockedPalette>> LOCKED_PALETTE =
            COMPONENTS.registerComponentType("locked_palette", builder -> builder
                    .persistent(LockedPalette.CODEC)
                    .networkSynchronized(LockedPalette.STREAM_CODEC));

    static {
        // Not used any more, but Minecraft deletes items that have an unknown component, and tools from earlier test
        // versions have these. Can be removed once no test world needs them.
        flag("exchanging");
        COMPONENTS.<String>registerComponentType("build_mode", builder -> builder
                .persistent(Codec.STRING)
                .networkSynchronized(ByteBufCodecs.STRING_UTF8));

        // The names from before the mod was renamed. Must come last, so that it covers everything above.
        COMPONENTS.getEntries().forEach(component ->
                COMPONENTS.addAlias(PaletteGadgets.oldId(component.getId().getPath()), component.getId()));
    }

    private static DeferredHolder<DataComponentType<?>, DataComponentType<Boolean>> flag(String name) {
        return COMPONENTS.registerComponentType(name, builder -> builder
                .persistent(Codec.BOOL)
                .networkSynchronized(ByteBufCodecs.BOOL));
    }

    private ModDataComponents() {}
}
