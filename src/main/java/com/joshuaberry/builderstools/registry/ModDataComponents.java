package com.joshuaberry.builderstools.registry;

import com.joshuaberry.builderstools.BuildersTools;
import com.joshuaberry.builderstools.area.BuildMode;
import com.joshuaberry.builderstools.item.GradientPoints;
import com.joshuaberry.builderstools.item.GradientSettings;
import com.joshuaberry.builderstools.item.RingSettings;
import com.joshuaberry.builderstools.item.ToolSettings;
import com.joshuaberry.builderstools.palette.Clumping;
import com.joshuaberry.builderstools.palette.LockedPalette;
import com.joshuaberry.builderstools.palette.SavedPalettes;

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
            DeferredRegister.createDataComponents(Registries.DATA_COMPONENT_TYPE, BuildersTools.MOD_ID);

    /** Side length of the area. The name dates from when there were a few fixed sizes; renaming it would lose old tools. */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<Integer>> AREA =
            COMPONENTS.registerComponentType("area_mode", builder -> builder
                    .persistent(ToolSettings.AREA_CODEC) // saved with the item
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
    /** The shape the Building Tool makes. */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<BuildMode>> BUILD_MODE =
            COMPONENTS.registerComponentType("build_mode", builder -> builder
                    .persistent(BuildMode.CODEC)
                    .networkSynchronized(BuildMode.STREAM_CODEC));

    /** How much a random mix gathers into patches. */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<Clumping>> CLUMPING =
            COMPONENTS.registerComponentType("clumping", builder -> builder
                    .persistent(Clumping.CODEC)
                    .networkSynchronized(Clumping.STREAM_CODEC));

    /** Size and action of the Ring Tool. */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<RingSettings>> RING =
            COMPONENTS.registerComponentType("ring", builder -> builder
                    .persistent(RingSettings.CODEC)
                    .networkSynchronized(RingSettings.STREAM_CODEC));
    /** The center of the Ring Tool's rings, including the dimension. Missing until the player sets it. */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<GlobalPos>> RING_CENTER =
            COMPONENTS.registerComponentType("ring_center", builder -> builder
                    .persistent(GlobalPos.CODEC)
                    .networkSynchronized(GlobalPos.STREAM_CODEC));

    /** Settings of the Gradient Tool. */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<GradientSettings>> GRADIENT =
            COMPONENTS.registerComponentType("gradient", builder -> builder
                    .persistent(GradientSettings.CODEC)
                    .networkSynchronized(GradientSettings.STREAM_CODEC));
    /** The area and direction of the Gradient Tool. */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<GradientPoints>> GRADIENT_POINTS =
            COMPONENTS.registerComponentType("gradient_points", builder -> builder
                    .persistent(GradientPoints.CODEC)
                    .networkSynchronized(GradientPoints.STREAM_CODEC));
    /** Palettes saved from the hotbar. Any tool can have these, though only the Gradient Tool uses them so far. */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<SavedPalettes>> SAVED_PALETTES =
            COMPONENTS.registerComponentType("saved_palettes", builder -> builder
                    .persistent(SavedPalettes.CODEC)
                    .networkSynchronized(SavedPalettes.STREAM_CODEC));

    /** The FE stored in a tool. */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<Integer>> ENERGY =
            COMPONENTS.registerComponentType("energy", builder -> builder
                    .persistent(ExtraCodecs.NON_NEGATIVE_INT)
                    .networkSynchronized(ByteBufCodecs.VAR_INT));

    /** Only present while the tool's pattern is locked. */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<LockedPalette>> LOCKED_PALETTE =
            COMPONENTS.registerComponentType("locked_palette", builder -> builder
                    .persistent(LockedPalette.CODEC)
                    .networkSynchronized(LockedPalette.STREAM_CODEC));

    static {
        // Not used any more, but Minecraft deletes items that have an unknown component, and Palette Wands from
        // earlier test versions have this one. Can be removed once no test world needs it.
        flag("exchanging");
    }

    private static DeferredHolder<DataComponentType<?>, DataComponentType<Boolean>> flag(String name) {
        return COMPONENTS.registerComponentType(name, builder -> builder
                .persistent(Codec.BOOL)
                .networkSynchronized(ByteBufCodecs.BOOL));
    }

    private ModDataComponents() {}
}
