package com.joshuaberry.builderstools.registry;

import com.joshuaberry.builderstools.BuildersTools;
import com.joshuaberry.builderstools.item.BuildingToolItem;
import com.joshuaberry.builderstools.item.GradientToolItem;
import com.joshuaberry.builderstools.item.RingToolItem;
import com.joshuaberry.builderstools.item.TexturiserItem;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * NeoForge: registries are only open for a short time during startup, so items can't be created in a plain static
 * field. A DeferredRegister collects the factories now and runs them at the right time. Use {@code BUILDING_TOOL.get()}
 * to get the actual item, but only after registration has happened.
 */
public final class ModItems {
    public static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(BuildersTools.MOD_ID);

    public static final DeferredItem<TexturiserItem> TEXTURISER =
            ITEMS.registerItem("texturiser", TexturiserItem::new, new Item.Properties().stacksTo(1));
    public static final DeferredItem<BuildingToolItem> BUILDING_TOOL =
            ITEMS.registerItem("building_tool", BuildingToolItem::new, new Item.Properties().stacksTo(1));
    public static final DeferredItem<RingToolItem> RING_TOOL =
            ITEMS.registerItem("ring_tool", RingToolItem::new, new Item.Properties().stacksTo(1));
    public static final DeferredItem<GradientToolItem> GRADIENT_TOOL =
            ITEMS.registerItem("gradient_tool", GradientToolItem::new, new Item.Properties().stacksTo(1));
    public static final DeferredItem<BlockItem> COAL_GENERATOR = ITEMS.registerSimpleBlockItem(ModBlocks.COAL_GENERATOR);

    static {
        // Items were renamed during development. These turn the old ones into the new ones when a world is loaded.
        ITEMS.addAlias(ResourceLocation.fromNamespaceAndPath(BuildersTools.MOD_ID, "palette_wand"), BUILDING_TOOL.getId());
        ITEMS.addAlias(ResourceLocation.fromNamespaceAndPath(BuildersTools.MOD_ID, "exchanging_tool"), TEXTURISER.getId());
    }

    private ModItems() {}
}
