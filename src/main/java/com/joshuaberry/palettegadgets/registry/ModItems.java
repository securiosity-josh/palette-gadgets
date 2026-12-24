package com.joshuaberry.palettegadgets.registry;

import com.joshuaberry.palettegadgets.PaletteGadgets;
import com.joshuaberry.palettegadgets.item.GradientGadgetItem;
import com.joshuaberry.palettegadgets.item.PolarArrayGadgetItem;
import com.joshuaberry.palettegadgets.item.RingGadgetItem;
import com.joshuaberry.palettegadgets.item.TexturiserGadgetItem;

import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * NeoForge: registries are only open for a short time during startup, so items can't be created in a plain static
 * field. A DeferredRegister collects the factories now and runs them at the right time. Use {@code RING_GADGET.get()}
 * to get the actual item, but only after registration has happened.
 */
public final class ModItems {
    public static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(PaletteGadgets.MOD_ID);

    public static final DeferredItem<TexturiserGadgetItem> TEXTURISER_GADGET =
            ITEMS.registerItem("texturiser_gadget", TexturiserGadgetItem::new, new Item.Properties().stacksTo(1));
    public static final DeferredItem<RingGadgetItem> RING_GADGET =
            ITEMS.registerItem("ring_gadget", RingGadgetItem::new, new Item.Properties().stacksTo(1));
    public static final DeferredItem<GradientGadgetItem> GRADIENT_GADGET =
            ITEMS.registerItem("gradient_gadget", GradientGadgetItem::new, new Item.Properties().stacksTo(1));
    public static final DeferredItem<PolarArrayGadgetItem> POLAR_ARRAY_GADGET =
            ITEMS.registerItem("polar_array_gadget", PolarArrayGadgetItem::new, new Item.Properties().stacksTo(1));
    public static final DeferredItem<BlockItem> COAL_GENERATOR = ITEMS.registerSimpleBlockItem(ModBlocks.COAL_GENERATOR);

    static {
        // Items were renamed during development. These turn the old ones into the new ones when a world is loaded.
        ITEMS.addAlias(PaletteGadgets.oldId("exchanging_tool"), TEXTURISER_GADGET.getId());
        ITEMS.addAlias(PaletteGadgets.oldId("texturiser"), TEXTURISER_GADGET.getId());
        ITEMS.addAlias(PaletteGadgets.oldId("ring_tool"), RING_GADGET.getId());
        ITEMS.addAlias(PaletteGadgets.oldId("gradient_tool"), GRADIENT_GADGET.getId());
        ITEMS.addAlias(PaletteGadgets.oldId("coal_generator"), COAL_GENERATOR.getId());
        // The Building Tool was removed. Without this it would vanish from old worlds, along with its charge.
        ITEMS.addAlias(PaletteGadgets.oldId("palette_wand"), TEXTURISER_GADGET.getId());
        ITEMS.addAlias(PaletteGadgets.oldId("building_tool"), TEXTURISER_GADGET.getId());
    }

    private ModItems() {}
}
