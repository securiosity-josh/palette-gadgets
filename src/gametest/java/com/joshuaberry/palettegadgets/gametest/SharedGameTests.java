package com.joshuaberry.palettegadgets.gametest;

import java.util.Arrays;
import java.util.List;

import com.joshuaberry.palettegadgets.Config;
import com.joshuaberry.palettegadgets.PaletteGadgets;
import com.joshuaberry.palettegadgets.energy.GadgetEnergy;
import com.joshuaberry.palettegadgets.generator.GeneratorSwitch;
import com.joshuaberry.palettegadgets.item.GadgetRun;
import com.joshuaberry.palettegadgets.item.GadgetSettings;
import com.joshuaberry.palettegadgets.item.PaletteGadgetItem;
import com.joshuaberry.palettegadgets.item.RingSettings;
import com.joshuaberry.palettegadgets.palette.LockedPalette;
import com.joshuaberry.palettegadgets.palette.WeightedEntry;
import com.joshuaberry.palettegadgets.placement.BlockPlacer;
import com.joshuaberry.palettegadgets.registry.ModCreativeTabs;
import com.joshuaberry.palettegadgets.registry.ModDataComponents;
import com.joshuaberry.palettegadgets.registry.ModItems;
import com.mojang.brigadier.exceptions.CommandSyntaxException;

import com.joshuaberry.palettegadgets.undo.UndoHistory;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.component.BundleContents;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.transfer.access.ItemAccess;
import net.neoforged.neoforge.transfer.energy.EnergyHandler;
import net.neoforged.neoforge.transfer.transaction.Transaction;

/**
 * Tests that run inside a real Minecraft server: {@code gradlew runGameTestServer}, or {@code /test runall} in the dev
 * client. They live in their own source set, so they are not included in the released jar. Each test gets an empty
 * 7x7x7 space, loaded from data/palettegadgets/structure/empty.nbt; positions are relative to its corner.
 */
public final class SharedGameTests {
    private static final BlockPos CENTER = new BlockPos(3, 1, 3);

    @GameTest
    public static void usesWhatIsLeftThenStops(GameTestHelper helper) {
        Player player = playerWith(helper, 5,
                new ItemStack(Items.STONE, 3), new ItemStack(Items.DIRT, 4), new ItemStack(Items.STICK, 5));
        floor(helper);
        click(helper, player, CENTER, Direction.UP);

        assertCount(helper, "stone placed", 3, countBlocks(helper, Blocks.STONE));
        assertCount(helper, "dirt placed", 4, countBlocks(helper, Blocks.DIRT));
        assertCount(helper, "sticks left", 5, player.getInventory().countItem(Items.STICK));
        helper.succeed();
    }

    @GameTest
    public static void onlyTheHotbarIsUsed(GameTestHelper helper) {
        Player player = playerWith(helper, 3, new ItemStack(Items.STONE, 2));
        player.getInventory().setItem(9, new ItemStack(Items.DIRT, 64)); // first slot of the main inventory
        floor(helper);
        click(helper, player, CENTER, Direction.UP);

        assertCount(helper, "stone placed", 2, countBlocks(helper, Blocks.STONE));
        assertCount(helper, "dirt left", 64, player.getInventory().countItem(Items.DIRT));
        helper.succeed();
    }

    @GameTest
    public static void creativeUsesNoItems(GameTestHelper helper) {
        Player player = playerWith(helper, 5, new ItemStack(Items.STONE, 1));
        player.getAbilities().instabuild = true;
        floor(helper);
        click(helper, player, CENTER, Direction.UP);

        assertCount(helper, "blocks placed", 25, countBlocks(helper, Blocks.STONE));
        assertCount(helper, "items left", 1, player.getInventory().countItem(Items.STONE));
        helper.succeed();
    }

    @GameTest
    public static void lockingAddsUpStacksOfTheSameBlock(GameTestHelper helper) {
        Player player = playerWith(helper, 1,
                new ItemStack(Items.STONE, 64), new ItemStack(Items.DIRT, 64), new ItemStack(Items.STONE, 64));
        ItemStack tool = player.getMainHandItem();
        PaletteGadgetItem.applySettings(player, tool, GadgetSettings.of(tool).withLocked(true));
        helper.assertTrue(palette(2 * 64, 64).equals(tool.get(ModDataComponents.LOCKED_PALETTE)), "Wrong ratio locked");

        PaletteGadgetItem.applySettings(player, tool, GadgetSettings.of(tool).withLocked(false));
        helper.assertTrue(!tool.has(ModDataComponents.LOCKED_PALETTE), "Should be unlocked");
        helper.succeed();
    }

    /** Locked at 3 stone : 1 dirt while holding 1 stone and 64 dirt. Following the hotbar would give almost all dirt. */
    @GameTest
    public static void lockedPatternIgnoresStackSizes(GameTestHelper helper) {
        Player player = playerWith(helper, 5, new ItemStack(Items.STONE, 1), new ItemStack(Items.DIRT, 64));
        player.getAbilities().instabuild = true;
        player.getMainHandItem().set(ModDataComponents.LOCKED_PALETTE, palette(3, 1));
        floor(helper);
        int stone = 0;
        for (int i = 0; i < 8; i++) {
            click(helper, player, CENTER, Direction.UP);
            stone += countBlocks(helper, Blocks.STONE);
            floor(helper);
        }
        // 150 of 200 expected. The limits are about 6 standard deviations away, so chance alone won't fail this.
        helper.assertTrue(stone > 112 && stone < 188, "Expected about 150 stone out of 200, got " + stone);
        helper.succeed();
    }

    @GameTest
    public static void lockedPatternStopsWhenABlockRunsOut(GameTestHelper helper) {
        Player player = playerWith(helper, 5, new ItemStack(Items.STONE, 2), new ItemStack(Items.DIRT, 64));
        player.getMainHandItem().set(ModDataComponents.LOCKED_PALETTE, palette(1000, 1));
        floor(helper);
        click(helper, player, CENTER, Direction.UP);
        assertCount(helper, "stone placed", 2, countBlocks(helper, Blocks.STONE));
        floor(helper);
        click(helper, player, CENTER, Direction.UP);
        assertCount(helper, "dirt placed after stone ran out", 0, countBlocks(helper, Blocks.DIRT));

        // Restocking continues the same pattern without locking again.
        player.getInventory().setItem(1, new ItemStack(Items.STONE, 64));
        click(helper, player, CENTER, Direction.UP);
        helper.assertTrue(countBlocks(helper, Blocks.STONE) > 2, "Should continue after restocking");
        helper.succeed();
    }

    /** The hotbar is full of other things, and the blocks are in two places. */
    @GameTest
    public static void lockedPatternLeavesTheHotbarAlone(GameTestHelper helper) {
        ItemStack[] full = new ItemStack[8];
        Arrays.setAll(full, i -> new ItemStack(Items.STICK));
        full[0] = new ItemStack(Items.STONE, 5);
        Player player = playerWith(helper, 5, full);
        player.getInventory().setItem(20, new ItemStack(Items.STONE, 10));
        player.getInventory().setItem(30, box(new ItemStack(Items.STONE, 12)));
        player.getMainHandItem().set(ModDataComponents.LOCKED_PALETTE, onlyStone());
        floor(helper);
        click(helper, player, CENTER, Direction.UP);

        // 10 from the inventory, then 12 from the box, and only then the hotbar.
        assertCount(helper, "blocks placed", 25, countBlocks(helper, Blocks.STONE));
        assertCount(helper, "stone in the hotbar", 2, player.getInventory().getItem(1).getCount());
        assertCount(helper, "stone in the box", 0, stored(player, 30));
        assertCount(helper, "sticks left", 7, player.getInventory().countItem(Items.STICK));
        helper.succeed();
    }

    @GameTest
    public static void undoPutsBlocksBackIntoStorage(GameTestHelper helper) {
        Player player = playerWith(helper, 5);
        player.getInventory().setItem(30, box(new ItemStack(Items.STONE, 40)));
        player.getMainHandItem().set(ModDataComponents.LOCKED_PALETTE, onlyStone());
        floor(helper);
        click(helper, player, CENTER, Direction.UP);
        assertCount(helper, "stone in the box", 15, stored(player, 30));
        UndoHistory.undoLast(player);
        assertCount(helper, "blocks left", 0, countBlocks(helper, Blocks.STONE));
        assertCount(helper, "stone in the box after undo", 40, stored(player, 30));
        assertCount(helper, "loose stone", 0, player.getInventory().countItem(Items.STONE));
        helper.succeed();
    }

    /** Bundles count as storage too. They close the gap when an item runs out, so the last one has to find its way back. */
    @GameTest
    public static void usesBlocksFromBundles(GameTestHelper helper) {
        Player player = playerWith(helper, 5);
        ItemStack bundle = new ItemStack(Items.BUNDLE);
        BundleContents.Mutable contents = new BundleContents.Mutable(BundleContents.EMPTY);
        contents.tryInsert(new ItemStack(Items.DIRT, 10));
        contents.tryInsert(new ItemStack(Items.STONE, 25));
        bundle.set(DataComponents.BUNDLE_CONTENTS, contents.toImmutable());
        player.getInventory().setItem(30, bundle);
        player.getMainHandItem().set(ModDataComponents.LOCKED_PALETTE, onlyStone());
        floor(helper);
        click(helper, player, CENTER, Direction.UP);
        assertCount(helper, "blocks placed", 25, countBlocks(helper, Blocks.STONE));
        assertCount(helper, "stone in the bundle", 0, bundled(player, Items.STONE));
        assertCount(helper, "dirt in the bundle", 10, bundled(player, Items.DIRT));
        UndoHistory.undoLast(player);
        assertCount(helper, "stone after undo", 25, bundled(player, Items.STONE) + player.getInventory().countItem(Items.STONE));
        assertCount(helper, "dirt after undo", 10, bundled(player, Items.DIRT));
        helper.succeed();
    }

    private static int bundled(Player player, Item item) {
        return player.getInventory().getItem(30).get(DataComponents.BUNDLE_CONTENTS).itemCopyStream()
                .filter(stack -> stack.is(item)).mapToInt(ItemStack::getCount).sum();
    }

    /** Torches can't go here, so every one that was taken out has to go back. */
    @GameTest
    public static void unusedBlocksGoBackIntoStorage(GameTestHelper helper) {
        Player player = playerWith(helper, 5);
        player.getInventory().setItem(30, box(new ItemStack(Items.TORCH, 3)));
        player.getMainHandItem().set(ModDataComponents.LOCKED_PALETTE,
                new LockedPalette(List.of(new WeightedEntry<>(Identifier.withDefaultNamespace("torch"), 1))));
        floor(helper);
        click(helper, player, CENTER, Direction.UP);
        int inBox = player.getInventory().getItem(30).get(DataComponents.CONTAINER).nonEmptyItemCopyStream().mapToInt(ItemStack::getCount).sum();
        assertCount(helper, "torches in the box", 3, inBox);
        helper.succeed();
    }

    private static ItemStack box(ItemStack contents) {
        ItemStack box = new ItemStack(Items.SHULKER_BOX);
        box.set(DataComponents.CONTAINER, ItemContainerContents.fromItems(List.of(contents)));
        return box;
    }

    private static int stored(Player player, int slot) {
        return player.getInventory().getItem(slot).get(DataComponents.CONTAINER).nonEmptyItemCopyStream()
                .filter(stack -> stack.is(Items.STONE)).mapToInt(ItemStack::getCount).sum();
    }

    @GameTest
    public static void lockedPatternSurvivesSavingEvenIfAModIsRemoved(GameTestHelper helper) {
        ItemStack tool = ModItems.TEXTURISER_GADGET.toStack();
        tool.set(ModDataComponents.LOCKED_PALETTE, new LockedPalette(List.of(
                new WeightedEntry<>(Identifier.withDefaultNamespace("stone"), 3),
                new WeightedEntry<>(Identifier.fromNamespaceAndPath("removed_mod", "marble"), 1))));
        ItemStack loaded = TestItems.saveAndLoad(helper, tool);
        helper.assertTrue(ItemStack.matches(tool, loaded), "Tool changed after saving and loading: " + loaded);
        helper.succeed();
    }

    @GameTest
    public static void creativeTabShowsTheTool(GameTestHelper helper) {
        CreativeModeTab tab = ModCreativeTabs.MAIN.get();
        tab.buildContents(new CreativeModeTab.ItemDisplayParameters(
                helper.getLevel().enabledFeatures(), false, helper.getLevel().registryAccess()));
        for (var gadget : List.of(ModItems.TEXTURISER_GADGET, ModItems.RING_GADGET, ModItems.GRADIENT_GADGET)) {
            helper.assertTrue(tab.contains(gadget.toStack()), "Not in the creative tab: " + gadget.getId());
        }
        helper.assertTrue(tab.contains(new ItemStack(ModItems.COAL_GENERATOR.get())) == GeneratorSwitch.isEnabled(),
                "Generator wrongly present or missing");
        helper.succeed();
    }

    @GameTest
    public static void recipesAreLoaded(GameTestHelper helper) {
        for (String name : List.of("texturiser_gadget", "ring_gadget", "gradient_gadget", "coal_generator")) {
            // The generator depends on the config and which mods are installed.
            boolean expected = !name.equals("coal_generator") || GeneratorSwitch.isEnabled();
            Identifier id = Identifier.fromNamespaceAndPath(PaletteGadgets.MOD_ID, name);
            helper.assertTrue(helper.getLevel().recipeAccess().byKey(ResourceKey.create(Registries.RECIPE, id)).isPresent() == expected, "Recipe wrongly present or missing: " + name);
            helper.assertTrue(helper.getLevel().getServer().getAdvancements().get(id.withPrefix("recipes/tools/")) != null == expected,
                    "Recipe unlock wrongly present or missing: " + name);
        }
        helper.succeed();
    }

    /** The mod and its items had other names before. Without the aliases, Minecraft would delete these items. */
    @GameTest
    public static void itemsFromBeforeTheRenameAreKept(GameTestHelper helper) throws CommandSyntaxException {
        ItemStack wand = load(helper, "{id:'builderstools:palette_wand',count:1,components:{'builderstools:area_mode':'5x5','builderstools:exchanging':1b}}");
        helper.assertTrue(wand.is(ModItems.TEXTURISER_GADGET.get()) && GadgetSettings.of(wand).area() == 5, "Got " + wand);
        // 17x17 was the biggest area before the limit became 16.
        ItemStack big = load(helper, "{id:'builderstools:exchanging_tool',count:1,components:{'builderstools:area_mode':'17x17'}}");
        helper.assertTrue(big.is(ModItems.TEXTURISER_GADGET.get()) && GadgetSettings.of(big).area() == 16, "Got " + big);
        ItemStack building = load(helper, "{id:'builderstools:building_tool',count:1,components:{'builderstools:build_mode':'stairs','builderstools:energy':1234}}");
        helper.assertTrue(building.is(ModItems.TEXTURISER_GADGET.get()) && GadgetEnergy.get(building) == 1234, "Got " + building);
        ItemStack ring = load(helper, "{id:'builderstools:ring_tool',count:1,components:{'builderstools:ring':{diameter:9,thickness:2,height:3,exchange:1b}}}");
        helper.assertTrue(ring.is(ModItems.RING_GADGET.get()) && GadgetSettings.of(ring).ring().equals(new RingSettings(9, 2, 3, true)), "Got " + ring);
        helper.assertTrue(load(helper, "{id:'builderstools:texturiser',count:1}").is(ModItems.TEXTURISER_GADGET.get()), "Lost the Texturiser Gadget");
        helper.assertTrue(load(helper, "{id:'builderstools:gradient_tool',count:1}").is(ModItems.GRADIENT_GADGET.get()), "Lost the Gradient Gadget");
        helper.assertTrue(load(helper, "{id:'builderstools:coal_generator',count:3}").is(ModItems.COAL_GENERATOR.get()), "Lost the Coal Generator");
        // They have to survive being saved in the new format too.
        for (ItemStack item : List.of(wand, big, building, ring)) {
            helper.assertTrue(ItemStack.matches(item, TestItems.saveAndLoad(helper, item)), "Not saved: " + item);
        }
        helper.succeed();
    }

    private static ItemStack load(GameTestHelper helper, String saved) throws CommandSyntaxException {
        return TestItems.load(helper, saved);
    }

    @GameTest
    public static void usesPowerPerBlockAndStopsWithoutIt(GameTestHelper helper) {
        Player player = playerWith(helper, 5, new ItemStack(Items.STONE, 64));
        ItemStack tool = player.getMainHandItem();
        int leftover = Config.exchangeCost() - 1;
        GadgetEnergy.set(tool, 10 * Config.exchangeCost() + leftover);
        floor(helper);
        click(helper, player, CENTER, Direction.UP);

        assertCount(helper, "blocks placed", 10, countBlocks(helper, Blocks.STONE));
        assertCount(helper, "items left", 54, player.getInventory().countItem(Items.STONE));
        assertCount(helper, "power left", leftover, GadgetEnergy.get(tool));
        helper.succeed();
    }

    /** Chargers can fill a tool, but nothing may drain it. */
    @GameTest
    public static void toolsCanBeChargedButNotDrained(GameTestHelper helper) {
        ItemStack tool = ModItems.TEXTURISER_GADGET.toStack();
        Player player = playerWith(helper, 1);
        player.getInventory().setItem(5, tool);
        EnergyHandler energy = ItemAccess.forPlayerSlot(player, 5).getCapability(Capabilities.Energy.ITEM);
        try (Transaction transaction = Transaction.openRoot()) {
            assertCount(helper, "accepted", 1000, energy.insert(1000, transaction));
            assertCount(helper, "drained", 0, energy.extract(1000, transaction));
            transaction.commit();
        }
        assertCount(helper, "stored", 1000, GadgetEnergy.get(player.getInventory().getItem(5)));
        helper.succeed();
    }

    /** Looks straight down from 20 blocks up, far beyond normal reach, and right-clicks. Needs open sky: other tests have a ceiling. */
    @GameTest(skyAccess = true)
    public static void worksAtRange(GameTestHelper helper) {
        Player player = playerWith(helper, 3, new ItemStack(Items.STONE, 64));
        floor(helper);
        Vec3 spot = Vec3.atBottomCenterOf(helper.absolutePos(CENTER.above(20)));
        player.snapTo(spot.x, spot.y, spot.z, 0, 90);
        player.getMainHandItem().use(helper.getLevel(), player, InteractionHand.MAIN_HAND);
        GadgetRun.finish(player);
        assertCount(helper, "blocks placed", 9, countBlocks(helper, Blocks.STONE));

        // Too far away: nothing should happen.
        floor(helper);
        player.snapTo(spot.x, spot.y + Config.toolRange(), spot.z, 0, 90);
        player.getMainHandItem().use(helper.getLevel(), player, InteractionHand.MAIN_HAND);
        GadgetRun.finish(player);
        assertCount(helper, "blocks placed from too far away", 0, countBlocks(helper, Blocks.STONE));
        helper.succeed();
    }

    /** Berries can't be planted on glass, so a hungry player starts eating them. The game reports that as a success too. */
    @GameTest
    public static void eatingDoesNotCountAsPlacing(GameTestHelper helper) {
        floor(helper);
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        player.getFoodData().setFoodLevel(10);
        ItemStack berries = new ItemStack(Items.SWEET_BERRIES, 5);
        player.setItemInHand(InteractionHand.MAIN_HAND, berries);
        BlockPos target = helper.absolutePos(CENTER.above());
        BlockHitResult hit = new BlockHitResult(Vec3.atBottomCenterOf(target), Direction.UP, target, false);
        helper.assertTrue(BlockPlacer.place(helper.getLevel(), player, InteractionHand.MAIN_HAND, berries, hit, target).isEmpty(),
                "Counted as placed");
        assertCount(helper, "berries left", 5, berries.getCount());
        helper.succeed();
    }

    /** Glass, because it drops nothing and so doesn't change what the player holds. */
    private static void floor(GameTestHelper helper) {
        BlockPos.betweenClosed(0, 1, 0, 6, 1, 6).forEach(pos -> helper.setBlock(pos, Blocks.GLASS));
    }

    private static LockedPalette onlyStone() {
        return new LockedPalette(List.of(new WeightedEntry<>(Identifier.withDefaultNamespace("stone"), 1)));
    }

    private static LockedPalette palette(int stone, int dirt) {
        return new LockedPalette(List.of(
                new WeightedEntry<>(Identifier.withDefaultNamespace("stone"), stone),
                new WeightedEntry<>(Identifier.withDefaultNamespace("dirt"), dirt)));
    }

    /** A survival player with the tool in slot 1 and the given items in the slots after it. */
    private static Player playerWith(GameTestHelper helper, int area, ItemStack... hotbar) {
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        ItemStack tool = ModItems.TEXTURISER_GADGET.toStack();
        tool.set(ModDataComponents.AREA, area);
        GadgetEnergy.set(tool, Config.toolCapacity());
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
        GadgetRun.finish(player); // it normally takes a moment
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
