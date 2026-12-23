package com.joshuaberry.builderstools.gametest;

import java.util.function.Consumer;

import com.joshuaberry.builderstools.BuildersTools;
import com.joshuaberry.builderstools.Config;
import com.joshuaberry.builderstools.energy.ToolEnergy;
import com.joshuaberry.builderstools.item.PaletteToolItem;
import com.joshuaberry.builderstools.item.ToolRun;
import com.joshuaberry.builderstools.registry.ModDataComponents;
import com.joshuaberry.builderstools.registry.ModItems;
import com.joshuaberry.builderstools.undo.UndoHistory;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.SlabType;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** Undo, and exchanging over time. The rule behind most of these: undo never creates items or destroys later work. */
@GameTestHolder(BuildersTools.MOD_ID)
@PrefixGameTestTemplate(false)
public final class UndoGameTests {
    private static final BlockPos CENTER = new BlockPos(3, 1, 3);
    private static final BlockPos ABOVE = CENTER.above();

    @GameTest(template = "empty")
    public static void undoingAnExchangeReturnsEverything(GameTestHelper helper) {
        floor(helper, Blocks.STONE);
        Player player = holding(helper, ModItems.TEXTURISER.get(), 5, new ItemStack(Items.GOLD_BLOCK, 64));
        click(helper, player, CENTER);
        assertItems(helper, player, Items.COBBLESTONE, 25);

        UndoHistory.undoLast(player);
        assertBlocks(helper, 1, Blocks.STONE, 25);
        assertItems(helper, player, Items.GOLD_BLOCK, 64);
        assertItems(helper, player, Items.COBBLESTONE, 0);

        // A second undo has nothing left to do, and must not hand out anything more.
        UndoHistory.undoLast(player);
        assertItems(helper, player, Items.GOLD_BLOCK, 64);
        helper.succeed();
    }

    /** If the drops have been put away or spent, undo waits for them rather than making free stone. */
    @GameTest(template = "empty")
    public static void undoNeedsTheDropsBack(GameTestHelper helper) {
        floor(helper, Blocks.STONE);
        Player player = holding(helper, ModItems.TEXTURISER.get(), 5, new ItemStack(Items.GOLD_BLOCK, 64));
        click(helper, player, CENTER);
        player.getInventory().clearOrCountMatchingItems(stack -> stack.is(Items.COBBLESTONE), 15, player.inventoryMenu.getCraftSlots());

        UndoHistory.undoLast(player);
        assertBlocks(helper, 1, Blocks.STONE, 10);
        assertItems(helper, player, Items.GOLD_BLOCK, 64 - 15);
        assertItems(helper, player, Items.COBBLESTONE, 0);

        player.getInventory().add(new ItemStack(Items.COBBLESTONE, 15));
        UndoHistory.undoLast(player);
        assertBlocks(helper, 1, Blocks.STONE, 25);
        assertItems(helper, player, Items.GOLD_BLOCK, 64);
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void undoingABuildRestoresWhatWasThere(GameTestHelper helper) {
        floor(helper, Blocks.DIRT);
        helper.setBlock(ABOVE.east(), Blocks.SHORT_GRASS);
        Player player = holding(helper, ModItems.BUILDING_TOOL.get(), 3, new ItemStack(Items.STONE, 64));
        click(helper, player, CENTER);
        assertBlocks(helper, 2, Blocks.STONE, 9);

        UndoHistory.undoLast(player);
        assertBlocks(helper, 2, Blocks.STONE, 0);
        helper.assertBlockPresent(Blocks.SHORT_GRASS, ABOVE.east());
        assertItems(helper, player, Items.STONE, 64);
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void clicksAreUndoneNewestFirst(GameTestHelper helper) {
        floor(helper, Blocks.STONE);
        Player player = holding(helper, ModItems.BUILDING_TOOL.get(), 1, new ItemStack(Items.GOLD_BLOCK, 64));
        click(helper, player, CENTER);
        click(helper, player, ABOVE);
        UndoHistory.undoLast(player);
        helper.assertBlockPresent(Blocks.GOLD_BLOCK, ABOVE);
        helper.assertBlockPresent(Blocks.AIR, ABOVE.above());
        UndoHistory.undoLast(player);
        helper.assertBlockPresent(Blocks.AIR, ABOVE);
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void undoLeavesLaterChangesAlone(GameTestHelper helper) {
        floor(helper, Blocks.STONE);
        Player player = holding(helper, ModItems.TEXTURISER.get(), 5, new ItemStack(Items.GOLD_BLOCK, 64));
        click(helper, player, CENTER);
        helper.setBlock(CENTER.east(), Blocks.DIAMOND_BLOCK);

        UndoHistory.undoLast(player);
        helper.assertBlockPresent(Blocks.DIAMOND_BLOCK, CENTER.east());
        assertBlocks(helper, 1, Blocks.STONE, 24);
        assertItems(helper, player, Items.GOLD_BLOCK, 63);
        assertItems(helper, player, Items.COBBLESTONE, 1);
        helper.succeed();
    }

    /** A chest may have been filled, and a slab doubled, since they were placed. Undoing would destroy the rest. */
    @GameTest(template = "empty")
    public static void undoNeverRemovesChestsOrDoubledSlabs(GameTestHelper helper) {
        floor(helper, Blocks.STONE);
        Player chests = holding(helper, ModItems.BUILDING_TOOL.get(), 1, new ItemStack(Items.CHEST, 1));
        click(helper, chests, CENTER);
        UndoHistory.undoLast(chests);
        helper.assertBlockPresent(Blocks.CHEST, ABOVE);
        assertItems(helper, chests, Items.CHEST, 0);

        Player slabs = holding(helper, ModItems.BUILDING_TOOL.get(), 1, new ItemStack(Items.OAK_SLAB, 1));
        click(helper, slabs, CENTER.east());
        helper.setBlock(ABOVE.east(), helper.getBlockState(ABOVE.east()).setValue(BlockStateProperties.SLAB_TYPE, SlabType.DOUBLE));
        UndoHistory.undoLast(slabs);
        helper.assertBlockPresent(Blocks.OAK_SLAB, ABOVE.east());
        assertItems(helper, slabs, Items.OAK_SLAB, 0);
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void undoInCreativeGivesNothing(GameTestHelper helper) {
        floor(helper, Blocks.STONE);
        Player player = holding(helper, ModItems.TEXTURISER.get(), 5, new ItemStack(Items.GOLD_BLOCK, 1));
        player.getAbilities().instabuild = true;
        click(helper, player, CENTER);
        // Switching to survival before undoing must not turn free blocks into items.
        player.getAbilities().instabuild = false;
        UndoHistory.undoLast(player);
        assertBlocks(helper, 1, Blocks.STONE, 25);
        assertItems(helper, player, Items.GOLD_BLOCK, 1);
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void undoRespectsClaims(GameTestHelper helper) {
        floor(helper, Blocks.STONE);
        Player player = holding(helper, ModItems.TEXTURISER.get(), 5, new ItemStack(Items.GOLD_BLOCK, 64));
        click(helper, player, CENTER);
        BlockPos claimed = helper.absolutePos(CENTER);
        Consumer<BlockEvent.BreakEvent> claim = event -> {
            if (event.getPos().equals(claimed)) {
                event.setCanceled(true);
            }
        };
        NeoForge.EVENT_BUS.addListener(BlockEvent.BreakEvent.class, claim);
        try {
            UndoHistory.undoLast(player);
        } finally {
            NeoForge.EVENT_BUS.unregister(claim);
        }
        helper.assertBlockPresent(Blocks.GOLD_BLOCK, CENTER);
        assertItems(helper, player, Items.GOLD_BLOCK, 63);
        assertItems(helper, player, Items.COBBLESTONE, 1);
        helper.succeed();
    }

    /** This and the next few tests let time pass normally, instead of finishing the exchange at once. */
    @GameTest(template = "empty")
    public static void exchangingRipplesOutOverTime(GameTestHelper helper) {
        floor(helper, Blocks.STONE);
        Player player = holding(helper, ModItems.TEXTURISER.get(), 5, new ItemStack(Items.GOLD_BLOCK, 64));
        startClick(helper, player, CENTER);
        helper.assertBlockPresent(Blocks.GOLD_BLOCK, CENTER);
        int atFirst = count(helper, 1, Blocks.GOLD_BLOCK);
        helper.assertTrue(atFirst < 5, "Should start small, but changed " + atFirst);

        helper.runAfterDelay(5, () -> {
            int later = count(helper, 1, Blocks.GOLD_BLOCK);
            helper.assertTrue(later > atFirst && later < 25, "Should be partway, but changed " + later);
        });
        helper.runAfterDelay(Config.exchangeTicks() + 5, () -> {
            assertBlocks(helper, 1, Blocks.GOLD_BLOCK, 25);
            helper.succeed();
        });
    }

    @GameTest(template = "empty")
    public static void buildingRipplesOutOverTime(GameTestHelper helper) {
        floor(helper, Blocks.STONE);
        Player player = holding(helper, ModItems.BUILDING_TOOL.get(), 5, new ItemStack(Items.GOLD_BLOCK, 64));
        startClick(helper, player, CENTER);
        helper.assertBlockPresent(Blocks.GOLD_BLOCK, ABOVE);
        int atFirst = count(helper, 2, Blocks.GOLD_BLOCK);
        helper.assertTrue(atFirst < 5, "Should start small, but placed " + atFirst);
        helper.runAfterDelay(20, () -> { // 5x5 takes 40 ticks
            int halfway = count(helper, 2, Blocks.GOLD_BLOCK);
            helper.assertTrue(halfway > 8 && halfway < 20, "Should be about halfway, but placed " + halfway);
        });
        helper.runAfterDelay(5 * Config.buildTicksPerWidth() + 5, () -> {
            assertBlocks(helper, 2, Blocks.GOLD_BLOCK, 25);
            assertItems(helper, player, Items.GOLD_BLOCK, 64 - 25);
            // The whole build is one click, so one undo takes it all back.
            UndoHistory.undoLast(player);
            assertBlocks(helper, 2, Blocks.GOLD_BLOCK, 0);
            assertItems(helper, player, Items.GOLD_BLOCK, 64);
            helper.succeed();
        });
    }

    @GameTest(template = "empty")
    public static void puttingTheToolAwayStopsAnExchange(GameTestHelper helper) {
        floor(helper, Blocks.STONE);
        Player player = holding(helper, ModItems.TEXTURISER.get(), 5, new ItemStack(Items.GOLD_BLOCK, 64));
        startClick(helper, player, CENTER);
        int before = count(helper, 1, Blocks.GOLD_BLOCK);
        player.getInventory().selected = 5;
        helper.runAfterDelay(Config.exchangeTicks() + 5, () -> {
            assertBlocks(helper, 1, Blocks.GOLD_BLOCK, before);
            // What was done can still be undone.
            UndoHistory.undoLast(player);
            assertBlocks(helper, 1, Blocks.STONE, 25);
            assertItems(helper, player, Items.GOLD_BLOCK, 64);
            helper.succeed();
        });
    }

    private static void floor(GameTestHelper helper, Block block) {
        BlockPos.betweenClosed(1, 1, 1, 5, 1, 5).forEach(pos -> helper.setBlock(pos, block));
    }

    private static Player holding(GameTestHelper helper, PaletteToolItem item, int area, ItemStack blocks) {
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        ItemStack tool = new ItemStack(item);
        ToolEnergy.set(tool, Config.toolCapacity());
        tool.set(ModDataComponents.AREA, area);
        player.getInventory().setItem(0, tool);
        player.getInventory().setItem(1, blocks);
        return player;
    }

    private static void startClick(GameTestHelper helper, Player player, BlockPos pos) {
        BlockPos absolute = helper.absolutePos(pos);
        player.getMainHandItem().useOn(new UseOnContext(player, InteractionHand.MAIN_HAND,
                new BlockHitResult(Vec3.atCenterOf(absolute).relative(Direction.UP, 0.5), Direction.UP, absolute, false)));
    }

    private static void click(GameTestHelper helper, Player player, BlockPos pos) {
        startClick(helper, player, pos);
        ToolRun.finish(player);
    }

    private static int count(GameTestHelper helper, int y, Block block) {
        int count = 0;
        for (BlockPos pos : BlockPos.betweenClosed(1, y, 1, 5, y, 5)) {
            if (helper.getBlockState(pos).is(block)) {
                count++;
            }
        }
        return count;
    }

    private static void assertBlocks(GameTestHelper helper, int y, Block block, int expected) {
        int actual = count(helper, y, block);
        helper.assertTrue(actual == expected, block + ": expected " + expected + ", got " + actual);
    }

    private static void assertItems(GameTestHelper helper, Player player, Item item, int expected) {
        int actual = player.getInventory().countItem(item);
        helper.assertTrue(actual == expected, item + " held: expected " + expected + ", got " + actual);
    }
}
