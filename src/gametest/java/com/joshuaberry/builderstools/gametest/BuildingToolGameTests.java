package com.joshuaberry.builderstools.gametest;

import java.util.Arrays;
import java.util.List;
import java.util.function.Consumer;

import com.joshuaberry.builderstools.BuildersTools;
import com.joshuaberry.builderstools.Config;
import com.joshuaberry.builderstools.energy.ToolEnergy;
import com.joshuaberry.builderstools.generator.GeneratorSwitch;
import com.joshuaberry.builderstools.item.PaletteToolItem;
import com.joshuaberry.builderstools.item.ToolRun;
import com.joshuaberry.builderstools.item.ToolSettings;
import com.joshuaberry.builderstools.palette.LockedPalette;
import com.joshuaberry.builderstools.palette.WeightedEntry;
import com.joshuaberry.builderstools.registry.ModCreativeTabs;
import com.joshuaberry.builderstools.registry.ModDataComponents;
import com.joshuaberry.builderstools.registry.ModItems;
import com.mojang.brigadier.exceptions.CommandSyntaxException;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.TagParser;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.energy.IEnergyStorage;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * Tests that run inside a real Minecraft server: {@code gradlew runGameTestServer}, or {@code /test runall} in the dev
 * client. They live in their own source set, so they are not included in the released jar. Each test gets an empty
 * 7x7x7 space, loaded from data/builderstools/structure/empty.nbt; positions are relative to its corner.
 */
@GameTestHolder(BuildersTools.MOD_ID)
@PrefixGameTestTemplate(false)
public final class BuildingToolGameTests {
    private static final BlockPos FLOOR = new BlockPos(3, 1, 3);
    private static final BlockPos ABOVE = FLOOR.above();

    @GameTest(template = "empty")
    public static void singleModePlacesAndUsesOneBlock(GameTestHelper helper) {
        Player player = playerWith(helper, 1, new ItemStack(Items.STONE, 10));
        helper.setBlock(FLOOR, Blocks.BEDROCK);
        click(helper, player, FLOOR, Direction.UP);

        helper.assertBlockPresent(Blocks.STONE, ABOVE);
        assertCount(helper, "blocks placed", 1, countBlocks(helper, Blocks.STONE));
        assertCount(helper, "items left", 9, player.getInventory().countItem(Items.STONE));
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void areaLiesFlatOnASideFace(GameTestHelper helper) {
        Player player = playerWith(helper, 5, new ItemStack(Items.STONE, 64));
        BlockPos wall = new BlockPos(3, 3, 3);
        helper.setBlock(wall, Blocks.BEDROCK);
        click(helper, player, wall, Direction.EAST);

        for (BlockPos pos : BlockPos.betweenClosed(4, 1, 1, 4, 5, 5)) {
            helper.assertBlockPresent(Blocks.STONE, pos);
        }
        assertCount(helper, "blocks placed", 25, countBlocks(helper, Blocks.STONE));
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void replacesGrassButNotSolidBlocks(GameTestHelper helper) {
        Player player = playerWith(helper, 3, new ItemStack(Items.STONE, 64));
        helper.setBlock(FLOOR, Blocks.DIRT);
        helper.setBlock(ABOVE, Blocks.SHORT_GRASS);
        helper.setBlock(ABOVE.east(), Blocks.GOLD_BLOCK);
        helper.setBlock(ABOVE.west(), Blocks.STONE_SLAB);
        // Clicking the grass itself should fill the grass, not the space above it.
        click(helper, player, ABOVE, Direction.UP);

        helper.assertBlockPresent(Blocks.STONE, ABOVE);
        helper.assertBlockPresent(Blocks.GOLD_BLOCK, ABOVE.east());
        helper.assertBlockPresent(Blocks.STONE_SLAB, ABOVE.west());
        assertCount(helper, "items left", 64 - 7, player.getInventory().countItem(Items.STONE));
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void slabsDoNotMergeIntoExistingSlabs(GameTestHelper helper) {
        Player player = playerWith(helper, 3, new ItemStack(Items.STONE_SLAB, 64));
        helper.setBlock(FLOOR, Blocks.BEDROCK);
        helper.setBlock(ABOVE.west(), Blocks.STONE_SLAB);
        click(helper, player, FLOOR, Direction.UP);

        assertCount(helper, "items left", 64 - 8, player.getInventory().countItem(Items.STONE_SLAB));
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void usesWhatIsLeftThenStops(GameTestHelper helper) {
        Player player = playerWith(helper, 5,
                new ItemStack(Items.STONE, 3), new ItemStack(Items.DIRT, 4), new ItemStack(Items.STICK, 5));
        helper.setBlock(FLOOR, Blocks.BEDROCK);
        click(helper, player, FLOOR, Direction.UP);

        assertCount(helper, "stone placed", 3, countBlocks(helper, Blocks.STONE));
        assertCount(helper, "dirt placed", 4, countBlocks(helper, Blocks.DIRT));
        assertCount(helper, "sticks left", 5, player.getInventory().countItem(Items.STICK));
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void onlyTheHotbarIsUsed(GameTestHelper helper) {
        Player player = playerWith(helper, 3, new ItemStack(Items.STONE, 2));
        player.getInventory().setItem(9, new ItemStack(Items.DIRT, 64)); // first slot of the main inventory
        helper.setBlock(FLOOR, Blocks.BEDROCK);
        click(helper, player, FLOOR, Direction.UP);

        assertCount(helper, "stone placed", 2, countBlocks(helper, Blocks.STONE));
        assertCount(helper, "dirt left", 64, player.getInventory().countItem(Items.DIRT));
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void creativeUsesNoItems(GameTestHelper helper) {
        Player player = playerWith(helper, 5, new ItemStack(Items.STONE, 1));
        player.getAbilities().instabuild = true;
        helper.setBlock(FLOOR, Blocks.BEDROCK);
        click(helper, player, FLOOR, Direction.UP);

        assertCount(helper, "blocks placed", 25, countBlocks(helper, Blocks.STONE));
        assertCount(helper, "items left", 1, player.getInventory().countItem(Items.STONE));
        helper.succeed();
    }

    /** Acts like a claim mod protecting one block: that block must be refunded and the rest still placed. */
    @GameTest(template = "empty")
    public static void cancelledPlacementIsRefunded(GameTestHelper helper) {
        Player player = playerWith(helper, 3, new ItemStack(Items.STONE, 9));
        helper.setBlock(FLOOR, Blocks.BEDROCK);
        BlockPos claimed = helper.absolutePos(ABOVE.east());
        Consumer<BlockEvent.EntityPlaceEvent> claim = event -> {
            if (event.getPos().equals(claimed)) {
                event.setCanceled(true);
            }
        };
        NeoForge.EVENT_BUS.addListener(BlockEvent.EntityPlaceEvent.class, claim);
        try {
            click(helper, player, FLOOR, Direction.UP);
        } finally {
            NeoForge.EVENT_BUS.unregister(claim);
        }

        helper.assertBlockPresent(Blocks.AIR, ABOVE.east());
        assertCount(helper, "blocks placed", 8, countBlocks(helper, Blocks.STONE));
        assertCount(helper, "items left", 1, player.getInventory().countItem(Items.STONE));
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void lockingAddsUpStacksOfTheSameBlock(GameTestHelper helper) {
        Player player = playerWith(helper, 1,
                new ItemStack(Items.STONE, 64), new ItemStack(Items.DIRT, 64), new ItemStack(Items.STONE, 64));
        ItemStack tool = player.getMainHandItem();
        PaletteToolItem.applySettings(player, tool, ToolSettings.of(tool).withLocked(true));
        helper.assertTrue(palette(2 * 64, 64).equals(tool.get(ModDataComponents.LOCKED_PALETTE)), "Wrong ratio locked");

        PaletteToolItem.applySettings(player, tool, ToolSettings.of(tool).withLocked(false));
        helper.assertTrue(!tool.has(ModDataComponents.LOCKED_PALETTE), "Should be unlocked");
        helper.succeed();
    }

    /** Locked at 3 stone : 1 dirt while holding 1 stone and 64 dirt. Following the hotbar would give almost all dirt. */
    @GameTest(template = "empty")
    public static void lockedPatternIgnoresStackSizes(GameTestHelper helper) {
        Player player = playerWith(helper, 5, new ItemStack(Items.STONE, 1), new ItemStack(Items.DIRT, 64));
        player.getAbilities().instabuild = true;
        player.getMainHandItem().set(ModDataComponents.LOCKED_PALETTE, palette(3, 1));
        helper.setBlock(FLOOR, Blocks.BEDROCK);
        int stone = 0;
        for (int i = 0; i < 8; i++) {
            click(helper, player, FLOOR, Direction.UP);
            stone += countBlocks(helper, Blocks.STONE);
            BlockPos.betweenClosed(1, 2, 1, 5, 2, 5).forEach(pos -> helper.setBlock(pos, Blocks.AIR));
        }
        // 150 of 200 expected. The limits are about 6 standard deviations away, so chance alone won't fail this.
        helper.assertTrue(stone > 112 && stone < 188, "Expected about 150 stone out of 200, got " + stone);
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void lockedPatternStopsWhenABlockRunsOut(GameTestHelper helper) {
        Player player = playerWith(helper, 5, new ItemStack(Items.STONE, 2), new ItemStack(Items.DIRT, 64));
        player.getMainHandItem().set(ModDataComponents.LOCKED_PALETTE, palette(1000, 1));
        helper.setBlock(FLOOR, Blocks.BEDROCK);
        click(helper, player, FLOOR, Direction.UP);
        int dirt = countBlocks(helper, Blocks.DIRT);
        click(helper, player, FLOOR.east(), Direction.UP);

        assertCount(helper, "stone placed", 2, countBlocks(helper, Blocks.STONE));
        assertCount(helper, "dirt placed after stone ran out", dirt, countBlocks(helper, Blocks.DIRT));

        // Restocking continues the same pattern without locking again.
        player.getInventory().setItem(1, new ItemStack(Items.STONE, 64));
        click(helper, player, FLOOR, Direction.NORTH);
        helper.assertTrue(countBlocks(helper, Blocks.STONE) > 2, "Should continue after restocking");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void lockedPatternRefillsTheSameSlot(GameTestHelper helper) {
        // The empty slot 1 must stay empty: refills belong in slot 2, where the stone was.
        Player player = playerWith(helper, 5, ItemStack.EMPTY, new ItemStack(Items.STONE, 2));
        player.getInventory().setItem(20, new ItemStack(Items.STONE, 10));
        player.getInventory().setItem(30, new ItemStack(Items.STONE, 64));
        player.getMainHandItem().set(ModDataComponents.LOCKED_PALETTE, onlyStone());
        helper.setBlock(FLOOR, Blocks.BEDROCK);
        click(helper, player, FLOOR, Direction.UP);

        assertCount(helper, "blocks placed", 25, countBlocks(helper, Blocks.STONE));
        assertCount(helper, "items left", 2 + 10 + 64 - 25, player.getInventory().countItem(Items.STONE));
        assertCount(helper, "items in the refilled slot", 64 - 13, player.getInventory().getItem(2).getCount());
        helper.assertTrue(player.getInventory().getItem(1).isEmpty(), "Refill went into the wrong slot");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void lockedPatternFetchesABlockThatRanOutEarlier(GameTestHelper helper) {
        Player player = playerWith(helper, 1);
        player.getInventory().setItem(20, new ItemStack(Items.STONE, 10));
        player.getMainHandItem().set(ModDataComponents.LOCKED_PALETTE, onlyStone());
        helper.setBlock(FLOOR, Blocks.BEDROCK);
        click(helper, player, FLOOR, Direction.UP);

        assertCount(helper, "blocks placed", 1, countBlocks(helper, Blocks.STONE));
        assertCount(helper, "items left", 9, player.getInventory().countItem(Items.STONE));
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void refillNeverReplacesOtherItems(GameTestHelper helper) {
        ItemStack[] full = new ItemStack[8];
        Arrays.setAll(full, i -> new ItemStack(Items.STICK));
        Player player = playerWith(helper, 1, full);
        player.getInventory().setItem(20, new ItemStack(Items.STONE, 10));
        player.getMainHandItem().set(ModDataComponents.LOCKED_PALETTE, onlyStone());
        helper.setBlock(FLOOR, Blocks.BEDROCK);
        click(helper, player, FLOOR, Direction.UP);

        assertCount(helper, "blocks placed", 0, countBlocks(helper, Blocks.STONE));
        assertCount(helper, "sticks left", 8, player.getInventory().countItem(Items.STICK));
        assertCount(helper, "stone left", 10, player.getInventory().countItem(Items.STONE));
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void lockedPatternSurvivesSavingEvenIfAModIsRemoved(GameTestHelper helper) {
        ItemStack tool = ModItems.BUILDING_TOOL.toStack();
        tool.set(ModDataComponents.LOCKED_PALETTE, new LockedPalette(List.of(
                new WeightedEntry<>(ResourceLocation.withDefaultNamespace("stone"), 3),
                new WeightedEntry<>(ResourceLocation.fromNamespaceAndPath("removed_mod", "marble"), 1))));
        var registries = helper.getLevel().registryAccess();
        ItemStack loaded = ItemStack.parse(registries, tool.save(registries)).orElse(ItemStack.EMPTY);
        helper.assertTrue(ItemStack.matches(tool, loaded), "Tool changed after saving and loading: " + loaded);
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void creativeTabShowsTheTool(GameTestHelper helper) {
        CreativeModeTab tab = ModCreativeTabs.MAIN.get();
        tab.buildContents(new CreativeModeTab.ItemDisplayParameters(
                helper.getLevel().enabledFeatures(), false, helper.getLevel().registryAccess()));
        helper.assertTrue(tab.contains(ModItems.BUILDING_TOOL.toStack()), "Tool is not in the creative tab");
        helper.assertTrue(tab.contains(new ItemStack(ModItems.COAL_GENERATOR.get())) == GeneratorSwitch.isEnabled(),
                "Generator wrongly present or missing");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void recipesAreLoaded(GameTestHelper helper) {
        for (String name : List.of("texturiser", "building_tool", "ring_tool", "gradient_tool", "coal_generator")) {
            // The generator depends on the config and which mods are installed.
            boolean expected = !name.equals("coal_generator") || GeneratorSwitch.isEnabled();
            ResourceLocation id = ResourceLocation.fromNamespaceAndPath(BuildersTools.MOD_ID, name);
            helper.assertTrue(helper.getLevel().getRecipeManager().byKey(id).isPresent() == expected, "Recipe wrongly present or missing: " + name);
            helper.assertTrue(helper.getLevel().getServer().getAdvancements().get(id.withPrefix("recipes/tools/")) != null == expected,
                    "Recipe unlock wrongly present or missing: " + name);
        }
        helper.succeed();
    }

    /** Worlds from before the split have Palette Wands, some with the old exchange setting. */
    @GameTest(template = "empty")
    public static void oldPaletteWandsBecomeBuildingTools(GameTestHelper helper) throws CommandSyntaxException {
        ItemStack loaded = ItemStack.parse(helper.getLevel().registryAccess(), TagParser.parseTag(
                "{id:'builderstools:palette_wand',count:1,components:{'builderstools:area_mode':'5x5','builderstools:exchanging':1b}}"))
                .orElse(ItemStack.EMPTY);
        helper.assertTrue(loaded.is(ModItems.BUILDING_TOOL.get()), "Got " + loaded);
        helper.assertTrue(ToolSettings.of(loaded).area() == 5, "Lost its settings");
        // 17x17 was the biggest area before the limit became 16.
        ItemStack big = ItemStack.parse(helper.getLevel().registryAccess(), TagParser.parseTag(
                "{id:'builderstools:exchanging_tool',count:1,components:{'builderstools:area_mode':'17x17'}}")).orElse(ItemStack.EMPTY);
        helper.assertTrue(big.is(ModItems.TEXTURISER.get()), "Exchanging Tools should become Texturisers, got " + big);
        helper.assertTrue(ToolSettings.of(big).area() == 16, "Area should be limited to 16");
        // And the new format has to survive saving too.
        var registries = helper.getLevel().registryAccess();
        helper.assertTrue(ItemStack.matches(big, ItemStack.parse(registries, big.save(registries)).orElse(ItemStack.EMPTY)), "Not saved");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void usesPowerPerBlockAndStopsWithoutIt(GameTestHelper helper) {
        Player player = playerWith(helper, 5, new ItemStack(Items.STONE, 64));
        ItemStack tool = player.getMainHandItem();
        int leftover = Config.buildCost() - 1;
        ToolEnergy.set(tool, 10 * Config.buildCost() + leftover);
        helper.setBlock(FLOOR, Blocks.BEDROCK);
        click(helper, player, FLOOR, Direction.UP);

        assertCount(helper, "blocks placed", 10, countBlocks(helper, Blocks.STONE));
        assertCount(helper, "items left", 54, player.getInventory().countItem(Items.STONE));
        assertCount(helper, "power left", leftover, ToolEnergy.get(tool));
        helper.succeed();
    }

    /** Chargers can fill a tool, but nothing may drain it. */
    @GameTest(template = "empty")
    public static void toolsCanBeChargedButNotDrained(GameTestHelper helper) {
        ItemStack tool = ModItems.BUILDING_TOOL.toStack();
        IEnergyStorage energy = tool.getCapability(Capabilities.EnergyStorage.ITEM);
        assertCount(helper, "accepted", 1000, energy.receiveEnergy(1000, false));
        assertCount(helper, "drained", 0, energy.extractEnergy(1000, false));
        assertCount(helper, "stored", 1000, ToolEnergy.get(tool));
        helper.succeed();
    }

    /** Looks straight down from 20 blocks up, far beyond normal reach, and right-clicks. Needs open sky: other tests have a ceiling. */
    @GameTest(template = "empty", skyAccess = true)
    public static void worksAtRange(GameTestHelper helper) {
        Player player = playerWith(helper, 3, new ItemStack(Items.STONE, 64));
        helper.setBlock(FLOOR, Blocks.BEDROCK);
        Vec3 spot = Vec3.atBottomCenterOf(helper.absolutePos(FLOOR.above(20)));
        player.moveTo(spot.x, spot.y, spot.z, 0, 90);
        player.getMainHandItem().use(helper.getLevel(), player, InteractionHand.MAIN_HAND);
        ToolRun.finish(player);
        assertCount(helper, "blocks placed", 9, countBlocks(helper, Blocks.STONE));

        // Too far away: nothing should happen.
        player.moveTo(spot.x, spot.y + Config.toolRange(), spot.z, 0, 90);
        player.getMainHandItem().use(helper.getLevel(), player, InteractionHand.MAIN_HAND);
        ToolRun.finish(player);
        assertCount(helper, "blocks placed", 9, countBlocks(helper, Blocks.STONE));
        helper.succeed();
    }

    private static LockedPalette onlyStone() {
        return new LockedPalette(List.of(new WeightedEntry<>(ResourceLocation.withDefaultNamespace("stone"), 1)));
    }

    private static LockedPalette palette(int stone, int dirt) {
        return new LockedPalette(List.of(
                new WeightedEntry<>(ResourceLocation.withDefaultNamespace("stone"), stone),
                new WeightedEntry<>(ResourceLocation.withDefaultNamespace("dirt"), dirt)));
    }

    /** A survival player with the tool in slot 1 and the given items in the slots after it. */
    private static Player playerWith(GameTestHelper helper, int area, ItemStack... hotbar) {
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        ItemStack tool = ModItems.BUILDING_TOOL.toStack();
        tool.set(ModDataComponents.AREA, area);
        ToolEnergy.set(tool, Config.toolCapacity());
        player.getInventory().setItem(0, tool);
        for (int i = 0; i < hotbar.length; i++) {
            player.getInventory().setItem(i + 1, hotbar[i]);
        }
        return player;
    }

    private static void click(GameTestHelper helper, Player player, BlockPos pos, Direction face) {
        BlockPos absolute = helper.absolutePos(pos);
        Vec3 location = Vec3.atCenterOf(absolute).relative(face, 0.5);
        player.getMainHandItem().useOn(new UseOnContext(player, InteractionHand.MAIN_HAND,
                new BlockHitResult(location, face, absolute, false)));
        ToolRun.finish(player); // building normally takes a moment
    }

    private static int countBlocks(GameTestHelper helper, Block block) {
        int count = 0;
        for (BlockPos pos : BlockPos.betweenClosed(0, 0, 0, 6, 6, 6)) {
            if (helper.getBlockState(pos).is(block)) {
                count++;
            }
        }
        return count;
    }

    private static void assertCount(GameTestHelper helper, String what, int expected, int actual) {
        helper.assertTrue(expected == actual, what + ": expected " + expected + ", got " + actual);
    }
}
