package com.joshuaberry.palettegadgets.gametest;

import java.util.List;
import java.util.Optional;
import java.util.function.UnaryOperator;

import com.joshuaberry.palettegadgets.Config;
import com.joshuaberry.palettegadgets.PaletteGadgets;
import com.joshuaberry.palettegadgets.area.FadeDirection;
import com.joshuaberry.palettegadgets.energy.GadgetEnergy;
import com.joshuaberry.palettegadgets.item.AnchoredGadgetItem;
import com.joshuaberry.palettegadgets.item.BlockPlan;
import com.joshuaberry.palettegadgets.item.GadgetRun;
import com.joshuaberry.palettegadgets.item.GadgetSettings;
import com.joshuaberry.palettegadgets.item.GradientPoints;
import com.joshuaberry.palettegadgets.item.GradientSettings;
import com.joshuaberry.palettegadgets.item.PaletteGadgetItem;
import com.joshuaberry.palettegadgets.palette.Clumping;
import com.joshuaberry.palettegadgets.palette.SavedPalettes;
import com.joshuaberry.palettegadgets.registry.ModDataComponents;
import com.joshuaberry.palettegadgets.registry.ModItems;
import com.joshuaberry.palettegadgets.undo.UndoHistory;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** The Gradient Gadget and saved palettes in a real world. The proportions are covered by the unit tests. */
@GameTestHolder(PaletteGadgets.MOD_ID)
@PrefixGameTestTemplate(false)
public final class GradientGadgetGameTests {
    private static final BlockPos CORNER_1 = new BlockPos(0, 1, 0);
    private static final BlockPos CORNER_2 = new BlockPos(6, 1, 6);
    private static final BlockPos END = new BlockPos(6, 1, 0);

    @GameTest(template = "empty")
    public static void exchangesAFloorFromOnePaletteToTheOther(GameTestHelper helper) {
        floor(helper);
        Player player = withPalettes(helper);
        change(player, gradient -> gradient.withBlendWidth(0)); // a hard edge, so every block is predictable
        sneakClick(helper, player, CORNER_1);
        sneakClick(helper, player, CORNER_2);
        change(player, gradient -> gradient.withSetDirection(true));
        sneakClick(helper, player, CORNER_1);
        sneakClick(helper, player, END);
        assertCount(helper, "stone before", 49, count(helper, Blocks.STONE));

        // One gold block too few, though there are plenty in total.
        player.getInventory().setItem(20, new ItemStack(Items.GOLD_BLOCK, 20));
        player.getInventory().setItem(21, new ItemStack(Items.DIAMOND_BLOCK, 64));
        click(helper, player, CORNER_1);
        assertCount(helper, "stone after a refused click", 49, count(helper, Blocks.STONE));

        player.getInventory().setItem(20, new ItemStack(Items.GOLD_BLOCK, 21));
        click(helper, player, CORNER_1);
        BlockPos.betweenClosed(0, 1, 0, 2, 1, 6).forEach(pos -> helper.assertBlockPresent(Blocks.GOLD_BLOCK, pos));
        BlockPos.betweenClosed(3, 1, 0, 6, 1, 6).forEach(pos -> helper.assertBlockPresent(Blocks.DIAMOND_BLOCK, pos));
        assertCount(helper, "gold left", 0, player.getInventory().countItem(Items.GOLD_BLOCK));
        assertCount(helper, "diamond left", 64 - 28, player.getInventory().countItem(Items.DIAMOND_BLOCK));
        assertCount(helper, "drops", 49, player.getInventory().countItem(Items.COBBLESTONE));
        assertCount(helper, "power used", 49 * Config.exchangeCost(), Config.toolCapacity() - GadgetEnergy.get(player.getMainHandItem()));

        UndoHistory.undoLast(player);
        assertCount(helper, "stone after undo", 49, count(helper, Blocks.STONE));
        assertCount(helper, "gold after undo", 21, player.getInventory().countItem(Items.GOLD_BLOCK));
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void placesAVerticalGradient(GameTestHelper helper) {
        helper.setBlock(CORNER_1, Blocks.STONE);
        helper.setBlock(6, 4, 0, Blocks.STONE);
        Player player = withPalettes(helper);
        change(player, gradient -> gradient.withBlendWidth(0).withExchange(false));
        sneakClick(helper, player, CORNER_1);
        sneakClick(helper, player, new BlockPos(6, 4, 0));
        helper.setBlock(0, 4, 1, Blocks.STONE); // outside the area, only to click on
        change(player, gradient -> gradient.withSetDirection(true));
        sneakClick(helper, player, new BlockPos(0, 4, 1));
        sneakClick(helper, player, CORNER_1); // from the top down
        player.getInventory().setItem(20, new ItemStack(Items.GOLD_BLOCK, 64));
        player.getInventory().setItem(21, new ItemStack(Items.DIAMOND_BLOCK, 64));
        click(helper, player, CORNER_1);
        assertCount(helper, "gold", 2 * 7 - 1, count(helper, Blocks.GOLD_BLOCK));
        assertCount(helper, "diamond", 2 * 7 - 1, count(helper, Blocks.DIAMOND_BLOCK));
        helper.assertBlockPresent(Blocks.GOLD_BLOCK, new BlockPos(3, 4, 0));
        helper.assertBlockPresent(Blocks.DIAMOND_BLOCK, new BlockPos(3, 1, 0));
        helper.succeed();
    }

    /** A new tool must be able to redo an area that is already a mix of blocks, without changing any other setting. */
    @GameTest(template = "empty")
    public static void redoesAFinishedGradient(GameTestHelper helper) {
        floor(helper);
        helper.setBlock(3, 1, 3, Blocks.ANDESITE);
        Player player = withPalettes(helper);
        player.getInventory().setItem(20, new ItemStack(Items.GOLD_BLOCK, 64));
        player.getInventory().setItem(21, new ItemStack(Items.DIAMOND_BLOCK, 64));
        change(player, gradient -> gradient.withBlendWidth(0));
        sneakClick(helper, player, CORNER_1);
        sneakClick(helper, player, CORNER_2);
        click(helper, player, CORNER_1);
        int gold = count(helper, Blocks.GOLD_BLOCK);
        assertCount(helper, "all blocks", 49, gold + count(helper, Blocks.DIAMOND_BLOCK));
        helper.assertBlockPresent(Blocks.GOLD_BLOCK, CORNER_1);

        change(player, gradient -> gradient.withPalettes("Second", "First"));
        player.getMainHandItem().set(ModDataComponents.FUZZY, false);
        click(helper, player, CORNER_1); // only the gold
        assertCount(helper, "gold with fuzzy off", 0, count(helper, Blocks.GOLD_BLOCK));
        player.getMainHandItem().set(ModDataComponents.FUZZY, true);
        click(helper, player, CORNER_1);
        helper.assertBlockPresent(Blocks.DIAMOND_BLOCK, CORNER_1);
        helper.assertBlockPresent(Blocks.GOLD_BLOCK, CORNER_2);
        assertCount(helper, "gold when redone", 49 - gold, count(helper, Blocks.GOLD_BLOCK));
        helper.succeed();
    }

    /** Clicks opposite corners, so a linear fade would be diagonal here. */
    @GameTest(template = "empty")
    public static void verticalFillsWholeLayers(GameTestHelper helper) {
        BlockPos.betweenClosed(0, 1, 0, 6, 4, 0).forEach(pos -> helper.setBlock(pos, Blocks.STONE));
        Player player = withPalettes(helper);
        player.getInventory().setItem(20, new ItemStack(Items.GOLD_BLOCK, 64));
        player.getInventory().setItem(21, new ItemStack(Items.DIAMOND_BLOCK, 64));
        change(player, gradient -> gradient.withBlendWidth(0).withDirection(FadeDirection.VERTICAL));
        sneakClick(helper, player, new BlockPos(6, 4, 0));
        sneakClick(helper, player, CORNER_1);
        click(helper, player, CORNER_1);
        BlockPos.betweenClosed(0, 1, 0, 6, 2, 0).forEach(pos -> helper.assertBlockPresent(Blocks.GOLD_BLOCK, pos));
        BlockPos.betweenClosed(0, 3, 0, 6, 4, 0).forEach(pos -> helper.assertBlockPresent(Blocks.DIAMOND_BLOCK, pos));

        // Only one layer, so there is no way up.
        sneakClick(helper, player, CORNER_1);
        sneakClick(helper, player, END);
        change(player, gradient -> gradient.withPalettes("Second", "First"));
        click(helper, player, CORNER_1);
        helper.assertBlockPresent(Blocks.GOLD_BLOCK, CORNER_1);
        helper.succeed();
    }

    /** What is shown before building has to be exactly what gets used, for every kind of blend. */
    @GameTest(template = "empty")
    public static void forecastMatchesWhatIsBuilt(GameTestHelper helper) {
        floor(helper);
        Player player = withPalettes(helper);
        sneakClick(helper, player, CORNER_1);
        sneakClick(helper, player, CORNER_2);
        ItemStack tool = player.getMainHandItem();
        tool.set(ModDataComponents.FUZZY, true);
        for (FadeDirection direction : List.of(FadeDirection.LINEAR, FadeDirection.RADIAL)) {
            for (Clumping clumping : List.of(Clumping.OFF, Clumping.LOW)) {
                tool.set(ModDataComponents.CLUMPING, clumping);
                change(player, gradient -> gradient.withDirection(direction));
                player.getInventory().setItem(20, new ItemStack(Items.GOLD_BLOCK, 64));
                player.getInventory().setItem(21, new ItemStack(Items.DIAMOND_BLOCK, 64));
                AnchoredGadgetItem.Forecast forecast = ((AnchoredGadgetItem) tool.getItem()).forecast(player, InteractionHand.MAIN_HAND, tool);
                helper.assertTrue(forecast.problem().isEmpty(), "Problem: " + forecast.problem());
                assertCount(helper, "blocks", 49, forecast.blocks());
                click(helper, player, CORNER_1);
                assertCount(helper, "stone left", 0, count(helper, Blocks.STONE));
                assertCount(helper, "kinds of blocks", 2, forecast.needs().size());
                for (BlockPlan.Need need : forecast.needs()) {
                    assertCount(helper, need + ", " + direction + ", " + clumping, need.needed(), count(helper, BuiltInRegistries.BLOCK.get(need.block())));
                }
                // Everything is right already, so another click must not waste anything.
                assertCount(helper, "blocks after", 0, ((AnchoredGadgetItem) tool.getItem()).forecast(player, InteractionHand.MAIN_HAND, tool).blocks());
                UndoHistory.undoLast(player);
            }
        }
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void refusesUntilEverythingIsSet(GameTestHelper helper) {
        floor(helper);
        Player player = withPalettes(helper);
        player.getInventory().setItem(20, new ItemStack(Items.GOLD_BLOCK, 64));
        player.getInventory().setItem(21, new ItemStack(Items.DIAMOND_BLOCK, 64));
        ItemStack tool = player.getMainHandItem();
        click(helper, player, CORNER_1); // no corners
        sneakClick(helper, player, CORNER_1);
        click(helper, player, CORNER_1); // one corner
        sneakClick(helper, player, CORNER_2);
        PaletteGadgetItem.deletePalette(tool, "Second");
        click(helper, player, CORNER_1); // no palette B
        assertCount(helper, "stone", 49, count(helper, Blocks.STONE));

        savePalette(player, "Second", Items.DIAMOND_BLOCK);
        GradientPoints points = tool.get(ModDataComponents.GRADIENT_POINTS);
        tool.set(ModDataComponents.GRADIENT_POINTS, new GradientPoints(Level.NETHER, points.corner1(), points.corner2(), points.start(), points.end(), points.center()));
        click(helper, player, CORNER_1); // another dimension
        assertCount(helper, "stone", 49, count(helper, Blocks.STONE));
        tool.set(ModDataComponents.GRADIENT_POINTS, points);
        click(helper, player, CORNER_1);
        assertCount(helper, "stone when all is set", 0, count(helper, Blocks.STONE));
        helper.succeed();
    }

    /** With the start and end nearby and the area far away, it has to say that it is about the area. */
    @GameTest(template = "empty")
    public static void saysWhenTheAreaIsFarAway(GameTestHelper helper) {
        floor(helper);
        Player player = withPalettes(helper);
        sneakClick(helper, player, CORNER_1);
        sneakClick(helper, player, CORNER_2);
        ItemStack tool = player.getMainHandItem();
        GradientPoints points = tool.get(ModDataComponents.GRADIENT_POINTS);
        BlockPos away = points.corner1().orElseThrow().above(100);
        tool.set(ModDataComponents.GRADIENT_POINTS, new GradientPoints(points.dimension(), Optional.of(away), Optional.of(away.east(3)),
                points.corner1(), points.corner2(), Optional.empty()));
        String problem = ((AnchoredGadgetItem) tool.getItem()).forecast(player, InteractionHand.MAIN_HAND, tool).problem().orElseThrow().toString();
        helper.assertTrue(problem.contains("gradient.too_far"), "Got " + problem);
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void palettesCanBeSavedOnAnyToolAndSurviveSaving(GameTestHelper helper) {
        for (ItemStack tool : List.of(ModItems.TEXTURISER_GADGET.toStack(), ModItems.GRADIENT_GADGET.toStack())) {
            Player player = helper.makeMockPlayer(GameType.SURVIVAL);
            player.getInventory().setItem(0, tool);
            PaletteGadgetItem.savePalette(player, tool, "Empty"); // no blocks to save
            helper.assertTrue(!tool.has(ModDataComponents.SAVED_PALETTES), "Saved an empty palette");
            player.getInventory().setItem(1, new ItemStack(Items.STONE, 48));
            player.getInventory().setItem(2, new ItemStack(Items.ANDESITE, 16));
            PaletteGadgetItem.savePalette(player, tool, "  Walls ");
            SavedPalettes saved = tool.get(ModDataComponents.SAVED_PALETTES);
            helper.assertTrue(saved.names().equals(List.of("Walls"))
                    && saved.find("Walls").orElseThrow().entries().stream().map(entry -> entry.weight()).toList().equals(List.of(48, 16)), "Got " + saved);
        }
        Player player = withPalettes(helper);
        ItemStack tool = player.getMainHandItem();
        GradientSettings settings = GadgetSettings.of(tool).gradient();
        helper.assertTrue(settings.paletteA().equals("First") && settings.paletteB().equals("Second"), "Got " + settings);
        floor(helper);
        sneakClick(helper, player, CORNER_1);
        sneakClick(helper, player, CORNER_2);
        var registries = helper.getLevel().registryAccess();
        ItemStack loaded = ItemStack.parse(registries, tool.save(registries)).orElse(ItemStack.EMPTY);
        helper.assertTrue(ItemStack.matches(tool, loaded), "Got " + loaded.getComponents());
        helper.succeed();
    }

    private static void floor(GameTestHelper helper) {
        BlockPos.betweenClosed(0, 1, 0, 6, 1, 6).forEach(pos -> helper.setBlock(pos, Blocks.STONE));
    }

    /** A player holding a charged tool with a gold and a diamond palette, but no blocks. */
    private static Player withPalettes(GameTestHelper helper) {
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        Vec3 stand = Vec3.atBottomCenterOf(helper.absolutePos(new BlockPos(3, 2, 3)));
        player.moveTo(stand.x, stand.y, stand.z, 0, 0);
        ItemStack tool = ModItems.GRADIENT_GADGET.toStack();
        GadgetEnergy.set(tool, Config.toolCapacity());
        player.getInventory().setItem(0, tool);
        savePalette(player, "First", Items.GOLD_BLOCK);
        savePalette(player, "Second", Items.DIAMOND_BLOCK);
        return player;
    }

    private static void savePalette(Player player, String name, Item item) {
        player.getInventory().setItem(1, new ItemStack(item, 64));
        PaletteGadgetItem.savePalette(player, player.getMainHandItem(), name);
        player.getInventory().setItem(1, ItemStack.EMPTY);
    }

    private static void change(Player player, UnaryOperator<GradientSettings> change) {
        ItemStack tool = player.getMainHandItem();
        GadgetSettings settings = GadgetSettings.of(tool);
        PaletteGadgetItem.applySettings(player, tool, settings.withGradient(change.apply(settings.gradient())));
    }

    private static void sneakClick(GameTestHelper helper, Player player, BlockPos pos) {
        player.setShiftKeyDown(true);
        click(helper, player, pos);
        player.setShiftKeyDown(false);
    }

    private static void click(GameTestHelper helper, Player player, BlockPos pos) {
        BlockPos absolute = helper.absolutePos(pos);
        player.getMainHandItem().useOn(new UseOnContext(player, InteractionHand.MAIN_HAND,
                new BlockHitResult(Vec3.atCenterOf(absolute).add(0, 0.5, 0), Direction.UP, absolute, false)));
        GadgetRun.finish(player);
    }

    private static int count(GameTestHelper helper, Block block) {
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
