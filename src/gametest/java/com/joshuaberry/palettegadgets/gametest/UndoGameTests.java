package com.joshuaberry.palettegadgets.gametest;

import java.util.List;
import java.util.function.Consumer;

import com.joshuaberry.palettegadgets.Config;
import com.joshuaberry.palettegadgets.PaletteGadgets;
import com.joshuaberry.palettegadgets.energy.GadgetEnergy;
import com.joshuaberry.palettegadgets.item.GadgetRun;
import com.joshuaberry.palettegadgets.item.PaletteGadgetItem;
import com.joshuaberry.palettegadgets.item.RingSettings;
import com.joshuaberry.palettegadgets.registry.ModDataComponents;
import com.joshuaberry.palettegadgets.registry.ModItems;
import com.joshuaberry.palettegadgets.undo.UndoHistory;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemContainerContents;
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
@GameTestHolder(PaletteGadgets.MOD_ID)
@PrefixGameTestTemplate(false)
public final class UndoGameTests {
    private static final BlockPos CENTER = new BlockPos(3, 1, 3);
    private static final BlockPos ABOVE = CENTER.above();

    @GameTest(template = "empty")
    public static void undoingAnExchangeReturnsEverything(GameTestHelper helper) {
        floor(helper, Blocks.STONE);
        Player player = holding(helper, ModItems.TEXTURISER_GADGET.get(), 5, new ItemStack(Items.GOLD_BLOCK, 64));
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

    /** Backpacks and pocket storage work the same way as this shulker box. Undo has to take the drops back out. */
    @GameTest(template = "empty")
    public static void dropsGoIntoStorageThatHasThem(GameTestHelper helper) {
        floor(helper, Blocks.STONE);
        Player player = holding(helper, ModItems.TEXTURISER_GADGET.get(), 5, new ItemStack(Items.GOLD_BLOCK, 64));
        player.getInventory().setItem(20, box(new ItemStack(Items.DIRT), new ItemStack(Items.COBBLESTONE, 50)));
        click(helper, player, CENTER);
        assertInBox(helper, player, 20, Items.COBBLESTONE, 64); // full, and the rest doesn't start a second stack
        assertItems(helper, player, Items.COBBLESTONE, 11);

        UndoHistory.undoLast(player);
        assertBlocks(helper, 1, Blocks.STONE, 25);
        assertInBox(helper, player, 20, Items.COBBLESTONE, 50);
        assertItems(helper, player, Items.COBBLESTONE, 0);
        assertItems(helper, player, Items.GOLD_BLOCK, 64);
        helper.succeed();
    }

    /** Stacked containers share their contents, so filling them would create items. */
    @GameTest(template = "empty")
    public static void dropsStayOutOfOtherStorage(GameTestHelper helper) {
        floor(helper, Blocks.STONE);
        Player player = holding(helper, ModItems.TEXTURISER_GADGET.get(), 5, new ItemStack(Items.GOLD_BLOCK, 64));
        player.getInventory().setItem(20, box(new ItemStack(Items.DIRT)));
        player.getInventory().setItem(21, box(new ItemStack(Items.COBBLESTONE)).copyWithCount(2));
        click(helper, player, CENTER);
        assertInBox(helper, player, 20, Items.COBBLESTONE, 0);
        assertInBox(helper, player, 21, Items.COBBLESTONE, 1);
        assertItems(helper, player, Items.COBBLESTONE, 25);
        helper.succeed();
    }

    private static ItemStack box(ItemStack... contents) {
        ItemStack box = new ItemStack(Items.SHULKER_BOX);
        box.set(DataComponents.CONTAINER, ItemContainerContents.fromItems(List.of(contents)));
        return box;
    }

    private static void assertInBox(GameTestHelper helper, Player player, int slot, Item item, int expected) {
        int found = player.getInventory().getItem(slot).get(DataComponents.CONTAINER).nonEmptyStream()
                .filter(stack -> stack.is(item)).mapToInt(ItemStack::getCount).sum();
        helper.assertTrue(found == expected, "Expected " + expected + " " + item + " in the box, but found " + found);
    }

    /** If the drops have been put away or spent, undo waits for them rather than making free stone. */
    @GameTest(template = "empty")
    public static void undoNeedsTheDropsBack(GameTestHelper helper) {
        floor(helper, Blocks.STONE);
        Player player = holding(helper, ModItems.TEXTURISER_GADGET.get(), 5, new ItemStack(Items.GOLD_BLOCK, 64));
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
        Player player = holdingDisc(helper, ABOVE, new ItemStack(Items.STONE, 64));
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
        Player player = holdingDisc(helper, ABOVE, new ItemStack(Items.GOLD_BLOCK, 64));
        click(helper, player, CENTER);
        setCenter(helper, player, ABOVE.above());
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
        Player player = holding(helper, ModItems.TEXTURISER_GADGET.get(), 5, new ItemStack(Items.GOLD_BLOCK, 64));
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
        Player chests = holdingDisc(helper, ABOVE, new ItemStack(Items.CHEST, 9));
        click(helper, chests, CENTER);
        UndoHistory.undoLast(chests);
        helper.assertBlockPresent(Blocks.CHEST, ABOVE);
        assertItems(helper, chests, Items.CHEST, 0);

        BlockPos high = ABOVE.above(2);
        Player slabs = holdingDisc(helper, high, new ItemStack(Items.OAK_SLAB, 9));
        click(helper, slabs, CENTER);
        helper.setBlock(high, helper.getBlockState(high).setValue(BlockStateProperties.SLAB_TYPE, SlabType.DOUBLE));
        UndoHistory.undoLast(slabs);
        helper.assertBlockPresent(Blocks.OAK_SLAB, high);
        assertItems(helper, slabs, Items.OAK_SLAB, 8);
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void undoInCreativeGivesNothing(GameTestHelper helper) {
        floor(helper, Blocks.STONE);
        Player player = holding(helper, ModItems.TEXTURISER_GADGET.get(), 5, new ItemStack(Items.GOLD_BLOCK, 1));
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
        Player player = holding(helper, ModItems.TEXTURISER_GADGET.get(), 5, new ItemStack(Items.GOLD_BLOCK, 64));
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
        Player player = holding(helper, ModItems.TEXTURISER_GADGET.get(), 5, new ItemStack(Items.GOLD_BLOCK, 64));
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
        Player player = holdingDisc(helper, ABOVE, new ItemStack(Items.GOLD_BLOCK, 64));
        RingSettings disc = new RingSettings(5, 3, 1, false);
        player.getMainHandItem().set(ModDataComponents.RING, disc);
        int blocks = disc.shape().positions(BlockPos.ZERO, 1).size();
        startClick(helper, player, CENTER);
        int atFirst = count(helper, 2, Blocks.GOLD_BLOCK);
        helper.assertTrue(atFirst > 0 && atFirst < 5, "Should start small, but placed " + atFirst);
        helper.runAfterDelay(18, () -> { // takes about 37 ticks
            int halfway = count(helper, 2, Blocks.GOLD_BLOCK);
            helper.assertTrue(halfway > 6 && halfway < 16, "Should be about halfway, but placed " + halfway);
        });
        helper.runAfterDelay(5 * Config.buildTicksPerWidth() + 5, () -> {
            assertBlocks(helper, 2, Blocks.GOLD_BLOCK, blocks);
            assertItems(helper, player, Items.GOLD_BLOCK, 64 - blocks);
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
        Player player = holding(helper, ModItems.TEXTURISER_GADGET.get(), 5, new ItemStack(Items.GOLD_BLOCK, 64));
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

    private static Player holding(GameTestHelper helper, PaletteGadgetItem item, int area, ItemStack blocks) {
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        ItemStack tool = new ItemStack(item);
        GadgetEnergy.set(tool, Config.toolCapacity());
        tool.set(ModDataComponents.AREA, area);
        player.getInventory().setItem(0, tool);
        player.getInventory().setItem(1, blocks);
        return player;
    }

    /** Holding a Ring Gadget set to place a solid 3x3 around a position. */
    private static Player holdingDisc(GameTestHelper helper, BlockPos center, ItemStack blocks) {
        Player player = holding(helper, ModItems.RING_GADGET.get(), 1, blocks);
        Vec3 stand = Vec3.atBottomCenterOf(helper.absolutePos(new BlockPos(0, 2, 0))); // has to be near the ring, but not in it
        player.moveTo(stand.x, stand.y, stand.z, 0, 0);
        player.getMainHandItem().set(ModDataComponents.RING, new RingSettings(3, 2, 1, false));
        setCenter(helper, player, center);
        return player;
    }

    private static void setCenter(GameTestHelper helper, Player player, BlockPos center) {
        player.getMainHandItem().set(ModDataComponents.RING_CENTER, GlobalPos.of(helper.getLevel().dimension(), helper.absolutePos(center)));
    }

    private static void startClick(GameTestHelper helper, Player player, BlockPos pos) {
        BlockPos absolute = helper.absolutePos(pos);
        player.getMainHandItem().useOn(new UseOnContext(player, InteractionHand.MAIN_HAND,
                new BlockHitResult(Vec3.atCenterOf(absolute).relative(Direction.UP, 0.5), Direction.UP, absolute, false)));
    }

    private static void click(GameTestHelper helper, Player player, BlockPos pos) {
        startClick(helper, player, pos);
        GadgetRun.finish(player);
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
