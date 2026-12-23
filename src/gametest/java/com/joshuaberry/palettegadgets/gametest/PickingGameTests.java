package com.joshuaberry.palettegadgets.gametest;

import com.joshuaberry.palettegadgets.Config;
import com.joshuaberry.palettegadgets.PaletteGadgets;
import com.joshuaberry.palettegadgets.energy.GadgetEnergy;
import com.joshuaberry.palettegadgets.item.GadgetRun;
import com.joshuaberry.palettegadgets.item.GadgetSettings;
import com.joshuaberry.palettegadgets.item.PaletteGadgetItem;
import com.joshuaberry.palettegadgets.registry.ModDataComponents;
import com.joshuaberry.palettegadgets.registry.ModItems;
import com.joshuaberry.palettegadgets.undo.UndoHistory;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** Picking a block with sneak + right-click, random mode and aiming at fluids. */
@GameTestHolder(PaletteGadgets.MOD_ID)
@PrefixGameTestTemplate(false)
public final class PickingGameTests {
    private static final BlockPos CENTER = new BlockPos(3, 1, 3);
    private static final BlockPos ABOVE = CENTER.above();
    private static final BlockPos SAMPLE = new BlockPos(0, 3, 0);

    @GameTest(template = "empty")
    public static void pickedBlockIsTheOnlyOneUsed(GameTestHelper helper) {
        floor(helper);
        Player player = holding(helper, 3);
        player.getInventory().setItem(1, new ItemStack(Items.DIRT, 64));
        player.getInventory().setItem(20, new ItemStack(Items.GOLD_BLOCK, 5)); // not in the hotbar
        pick(helper, player, Blocks.GOLD_BLOCK);
        assertCount(helper, "blocks placed while picking", 0, count(helper, Blocks.DIRT));

        click(helper, player, CENTER, Direction.UP);
        // Runs out after 5, and must not switch to dirt.
        assertCount(helper, "gold", 5, count(helper, Blocks.GOLD_BLOCK) - 1);
        assertCount(helper, "dirt", 0, count(helper, Blocks.DIRT));
        assertCount(helper, "power used", 5 * Config.exchangeCost(), Config.toolCapacity() - GadgetEnergy.get(player.getMainHandItem()));
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void randomSwitchesBackAndRemembersThePickedBlock(GameTestHelper helper) {
        floor(helper);
        Player player = holding(helper, 3);
        player.getInventory().setItem(1, new ItemStack(Items.DIRT, 64));
        player.getInventory().setItem(20, new ItemStack(Items.GOLD_BLOCK, 64));
        pick(helper, player, Blocks.GOLD_BLOCK);
        click(helper, player, CENTER, Direction.UP);
        assertCount(helper, "gold", 9, count(helper, Blocks.GOLD_BLOCK) - 1);
        assertCount(helper, "dirt", 0, count(helper, Blocks.DIRT));
        UndoHistory.undoLast(player);
        assertCount(helper, "gold after undo", 64, player.getInventory().countItem(Items.GOLD_BLOCK));

        ItemStack tool = player.getMainHandItem();
        PaletteGadgetItem.applySettings(player, tool, GadgetSettings.of(tool).withRandom(true));
        click(helper, player, CENTER, Direction.UP);
        assertCount(helper, "dirt in random mode", 9, count(helper, Blocks.DIRT));

        // The picked block is remembered for switching back.
        PaletteGadgetItem.applySettings(player, tool, GadgetSettings.of(tool).withRandom(false));
        click(helper, player, CENTER, Direction.UP);
        assertCount(helper, "gold again", 9, count(helper, Blocks.GOLD_BLOCK) - 1);
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void nothingHappensWithoutAPickedBlock(GameTestHelper helper) {
        floor(helper);
        Player player = holding(helper, 3);
        player.getInventory().setItem(1, new ItemStack(Items.DIRT, 64));
        player.getMainHandItem().set(ModDataComponents.RANDOM, false);
        click(helper, player, CENTER, Direction.UP);
        assertCount(helper, "dirt", 0, count(helper, Blocks.DIRT));
        // A block whose mod was removed must not crash either.
        player.getMainHandItem().set(ModDataComponents.SELECTED_BLOCK, ResourceLocation.fromNamespaceAndPath("removed_mod", "marble"));
        click(helper, player, CENTER, Direction.UP);
        assertCount(helper, "dirt", 0, count(helper, Blocks.DIRT));
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void creativeNeedsNoItemsForThePickedBlock(GameTestHelper helper) {
        floor(helper);
        Player player = holding(helper, 3);
        player.getAbilities().instabuild = true;
        pick(helper, player, Blocks.GOLD_BLOCK);
        click(helper, player, CENTER, Direction.UP);
        assertCount(helper, "gold", 9, count(helper, Blocks.GOLD_BLOCK) - 1);
        assertCount(helper, "gold held", 0, player.getInventory().countItem(Items.GOLD_BLOCK));
        helper.succeed();
    }

    /** A stone basin with water two blocks deep. Without the setting the gadgets aim at the bottom, with it at the surface. */
    @GameTest(template = "empty")
    public static void fluidsSettingAimsAtTheSurface(GameTestHelper helper) {
        BlockPos.betweenClosed(1, 1, 1, 5, 3, 5).forEach(pos -> helper.setBlock(pos, Blocks.STONE));
        BlockPos.betweenClosed(2, 2, 2, 4, 3, 4).forEach(pos -> helper.setBlock(pos, Blocks.WATER));
        Player player = holding(helper, 3);
        player.getInventory().setItem(1, new ItemStack(Items.DIRT, 64));
        Vec3 stand = Vec3.atBottomCenterOf(helper.absolutePos(new BlockPos(3, 4, 3)));
        player.moveTo(stand.x, stand.y, stand.z, 0, 90);
        for (boolean fluids : new boolean[] {false, true}) {
            player.getMainHandItem().set(ModDataComponents.FLUIDS, fluids);
            // Minecraft reports the bottom as clicked either way.
            click(helper, player, CENTER, Direction.UP);
            int expected = fluids ? 3 : 1;
            BlockPos.betweenClosed(2, expected, 2, 4, expected, 4).forEach(pos -> helper.assertBlockPresent(Blocks.DIRT, pos));
            assertCount(helper, "dirt", 9, count(helper, Blocks.DIRT));
            UndoHistory.undoLast(player);
            BlockPos.betweenClosed(2, 2, 2, 4, 3, 4).forEach(pos -> helper.assertBlockPresent(Blocks.WATER, pos));
            assertCount(helper, "dirt returned", 64, player.getInventory().countItem(Items.DIRT));
        }
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void newSettingsSurviveSaving(GameTestHelper helper) {
        ItemStack tool = ModItems.TEXTURISER_GADGET.toStack();
        tool.set(ModDataComponents.RANDOM, false);
        tool.set(ModDataComponents.SELECTED_BLOCK, ResourceLocation.fromNamespaceAndPath("removed_mod", "marble"));
        var registries = helper.getLevel().registryAccess();
        ItemStack loaded = ItemStack.parse(registries, tool.save(registries)).orElse(ItemStack.EMPTY);
        helper.assertTrue(ItemStack.matches(tool, loaded), "Got " + loaded);
        helper.succeed();
    }

    private static void floor(GameTestHelper helper) {
        BlockPos.betweenClosed(0, 1, 0, 6, 1, 6).forEach(pos -> helper.setBlock(pos, Blocks.STONE));
    }

    private static Player holding(GameTestHelper helper, int area) {
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        ItemStack tool = ModItems.TEXTURISER_GADGET.toStack();
        GadgetEnergy.set(tool, Config.toolCapacity());
        tool.set(ModDataComponents.AREA, area);
        player.getInventory().setItem(0, tool);
        return player;
    }

    /** Sneak + right-clicks a sample block, which stays in the world and so is counted by {@link #count}. */
    private static void pick(GameTestHelper helper, Player player, Block block) {
        helper.setBlock(SAMPLE, block);
        player.setShiftKeyDown(true);
        click(helper, player, SAMPLE, Direction.UP);
        player.setShiftKeyDown(false);
    }

    private static void click(GameTestHelper helper, Player player, BlockPos pos, Direction side) {
        BlockPos absolute = helper.absolutePos(pos);
        player.getMainHandItem().useOn(new UseOnContext(player, InteractionHand.MAIN_HAND,
                new BlockHitResult(Vec3.atCenterOf(absolute).relative(side, 0.5), side, absolute, false)));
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
