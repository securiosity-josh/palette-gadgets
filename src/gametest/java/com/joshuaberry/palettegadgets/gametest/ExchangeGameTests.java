package com.joshuaberry.palettegadgets.gametest;

import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;

import com.joshuaberry.palettegadgets.Config;
import com.joshuaberry.palettegadgets.PaletteGadgets;
import com.joshuaberry.palettegadgets.energy.GadgetEnergy;
import com.joshuaberry.palettegadgets.item.ArraySettings;
import com.joshuaberry.palettegadgets.item.GadgetRun;
import com.joshuaberry.palettegadgets.item.GadgetSettings;
import com.joshuaberry.palettegadgets.item.GradientSettings;
import com.joshuaberry.palettegadgets.item.PaletteGadgetItem;
import com.joshuaberry.palettegadgets.item.RingSettings;
import com.joshuaberry.palettegadgets.palette.Clumping;
import com.joshuaberry.palettegadgets.registry.ModDataComponents;
import com.joshuaberry.palettegadgets.registry.ModItems;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.Half;
import net.minecraft.world.level.block.state.properties.SlabType;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.ICancellableEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** Tests for the Texturiser Gadget. Each test uses a 5x5 floor with its middle at CENTER. */
@GameTestHolder(PaletteGadgets.MOD_ID)
@PrefixGameTestTemplate(false)
public final class ExchangeGameTests {
    private static final BlockPos CENTER = new BlockPos(3, 1, 3);

    @GameTest(template = "empty")
    public static void connectedDoesNotJumpAcrossOtherBlocks(GameTestHelper helper) {
        dividedFloor(helper);
        Player player = exchanger(helper, false, true, new ItemStack(Items.GOLD_BLOCK, 64));
        click(helper, player, CENTER);
        assertCounts(helper, 15, 5, 5); // three columns of gold, the andesite, then one column of untouched stone
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void unconnectedSwapsAllOfTheClickedType(GameTestHelper helper) {
        dividedFloor(helper);
        Player player = exchanger(helper, false, false, new ItemStack(Items.GOLD_BLOCK, 64));
        click(helper, player, CENTER);
        assertCounts(helper, 20, 5, 0);
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void fuzzySwapsEveryType(GameTestHelper helper) {
        dividedFloor(helper);
        Player player = exchanger(helper, true, true, new ItemStack(Items.GOLD_BLOCK, 64));
        click(helper, player, CENTER);
        assertCounts(helper, 25, 0, 0);
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void survivalGivesMiningDropsOutsideTheHotbar(GameTestHelper helper) {
        floor(helper, Blocks.STONE);
        Player player = exchanger(helper, false, true, new ItemStack(Items.GOLD_BLOCK, 64));
        click(helper, player, CENTER);

        assertEqual(helper, "gold left", 64 - 25, player.getInventory().countItem(Items.GOLD_BLOCK));
        assertEqual(helper, "cobblestone gained", 25, player.getInventory().countItem(Items.COBBLESTONE));
        for (int slot = 0; slot < 9; slot++) {
            helper.assertTrue(!player.getInventory().getItem(slot).is(Items.COBBLESTONE), "Drops went into the hotbar");
        }
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void creativeUsesAndGivesNothing(GameTestHelper helper) {
        floor(helper, Blocks.STONE);
        Player player = exchanger(helper, false, true, new ItemStack(Items.GOLD_BLOCK, 1));
        player.getAbilities().instabuild = true;
        click(helper, player, CENTER);

        assertCounts(helper, 25, 0, 0);
        assertEqual(helper, "gold left", 1, player.getInventory().countItem(Items.GOLD_BLOCK));
        assertEqual(helper, "cobblestone gained", 0, player.getInventory().countItem(Items.COBBLESTONE));
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void blocksAlreadyRightAreLeftAlone(GameTestHelper helper) {
        floor(helper, Blocks.GOLD_BLOCK);
        Player player = exchanger(helper, true, false, new ItemStack(Items.GOLD_BLOCK, 64));
        click(helper, player, CENTER);
        assertEqual(helper, "gold left", 64, player.getInventory().countItem(Items.GOLD_BLOCK));
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void neverSwapsChestsBedrockOrDoors(GameTestHelper helper) {
        floor(helper, Blocks.STONE);
        helper.setBlock(CENTER.east(), Blocks.CHEST);
        helper.setBlock(CENTER.west(), Blocks.BEDROCK);
        helper.setBlock(CENTER.north(), Blocks.OAK_DOOR);
        Player player = exchanger(helper, true, false, new ItemStack(Items.GOLD_BLOCK, 64));
        click(helper, player, CENTER);

        helper.assertBlockPresent(Blocks.CHEST, CENTER.east());
        helper.assertBlockPresent(Blocks.BEDROCK, CENTER.west());
        assertEqual(helper, "gold placed", 22, count(helper, Blocks.GOLD_BLOCK));
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void coveredBlocksAreSkippedAndTorchesStayUp(GameTestHelper helper) {
        floor(helper, Blocks.STONE);
        helper.setBlock(CENTER.east().above(), Blocks.IRON_BLOCK);
        helper.setBlock(CENTER.west().above(), Blocks.TORCH);
        Player player = exchanger(helper, false, false, new ItemStack(Items.GOLD_BLOCK, 64));
        click(helper, player, CENTER);

        helper.assertBlockPresent(Blocks.STONE, CENTER.east());
        helper.assertBlockPresent(Blocks.GOLD_BLOCK, CENTER.west());
        helper.assertBlockPresent(Blocks.TORCH, CENTER.west().above());
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void stairsKeepTheirDirection(GameTestHelper helper) {
        BlockState old = Blocks.OAK_STAIRS.defaultBlockState()
                .setValue(StairBlock.FACING, Direction.WEST).setValue(StairBlock.HALF, Half.TOP);
        helper.setBlock(CENTER, old);
        Player player = exchanger(helper, false, true, new ItemStack(Items.BIRCH_STAIRS, 1));
        click(helper, player, CENTER);

        BlockState now = helper.getBlockState(CENTER);
        helper.assertTrue(now.is(Blocks.BIRCH_STAIRS) && now.getValue(StairBlock.FACING) == Direction.WEST
                && now.getValue(StairBlock.HALF) == Half.TOP, "Got " + now);
        helper.succeed();
    }

    /** One slab must never turn into two. */
    @GameTest(template = "empty")
    public static void doubleSlabsAreNotDuplicated(GameTestHelper helper) {
        helper.setBlock(CENTER, Blocks.OAK_SLAB.defaultBlockState()
                .setValue(BlockStateProperties.SLAB_TYPE, SlabType.DOUBLE));
        Player player = exchanger(helper, false, true, new ItemStack(Items.BIRCH_SLAB, 1));
        click(helper, player, CENTER);

        BlockState now = helper.getBlockState(CENTER);
        helper.assertTrue(now.is(Blocks.BIRCH_SLAB) && now.getValue(BlockStateProperties.SLAB_TYPE)
                != SlabType.DOUBLE, "Got " + now);
        assertEqual(helper, "oak slabs returned", 2, player.getInventory().countItem(Items.OAK_SLAB));
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void claimBlockingBreakingIsRespected(GameTestHelper helper) {
        checkClaim(helper, BlockEvent.BreakEvent.class);
    }

    @GameTest(template = "empty")
    public static void claimBlockingPlacingIsRespected(GameTestHelper helper) {
        checkClaim(helper, BlockEvent.EntityPlaceEvent.class);
    }

    /** Protects one block by cancelling the given event. It must stay, cost nothing and drop nothing. */
    private static <T extends BlockEvent & ICancellableEvent> void checkClaim(GameTestHelper helper, Class<T> type) {
        floor(helper, Blocks.STONE);
        Player player = exchanger(helper, false, true, new ItemStack(Items.GOLD_BLOCK, 64));
        BlockPos claimed = helper.absolutePos(CENTER.east());
        AtomicInteger events = new AtomicInteger();
        Consumer<T> claim = event -> {
            // Other tests run at the same time in the same world, so only count events from this floor.
            if (event.getPos().closerThan(helper.absolutePos(CENTER), 4)) {
                events.incrementAndGet();
            }
            if (event.getPos().equals(claimed)) {
                event.setCanceled(true);
            }
        };
        NeoForge.EVENT_BUS.addListener(type, claim);
        try {
            click(helper, player, CENTER);
        } finally {
            NeoForge.EVENT_BUS.unregister(claim);
        }

        helper.assertBlockPresent(Blocks.STONE, CENTER.east());
        assertCounts(helper, 24, 0, 1);
        assertEqual(helper, "events, one per block", 25, events.get());
        assertEqual(helper, "gold left", 64 - 24, player.getInventory().countItem(Items.GOLD_BLOCK));
        assertEqual(helper, "cobblestone gained", 24, player.getInventory().countItem(Items.COBBLESTONE));
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void menuSettingsAreApplied(GameTestHelper helper) {
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        ItemStack tool = ModItems.TEXTURISER_GADGET.toStack();
        helper.assertTrue(GadgetSettings.of(tool).equals(new GadgetSettings(1, false, true, false, true, Clumping.OFF, false, RingSettings.DEFAULT, GradientSettings.DEFAULT, ArraySettings.DEFAULT)), "Wrong defaults");

        GadgetSettings changed = new GadgetSettings(9, true, false, false, false, Clumping.HIGH, true, RingSettings.DEFAULT, GradientSettings.DEFAULT, ArraySettings.DEFAULT);
        PaletteGadgetItem.applySettings(player, tool, changed);
        helper.assertTrue(GadgetSettings.of(tool).equals(changed), "Settings were not applied");
        // There are no blocks in the hotbar to lock, so locking must fail without changing anything.
        PaletteGadgetItem.applySettings(player, tool, changed.withLocked(true));
        helper.assertTrue(GadgetSettings.of(tool).equals(changed), "Locked an empty pattern");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void usesPowerPerBlock(GameTestHelper helper) {
        floor(helper, Blocks.STONE);
        Player player = exchanger(helper, false, true, new ItemStack(Items.GOLD_BLOCK, 64));
        GadgetEnergy.set(player.getMainHandItem(), 7 * Config.exchangeCost());
        click(helper, player, CENTER);
        assertCounts(helper, 7, 0, 18);
        assertEqual(helper, "power left", 0, GadgetEnergy.get(player.getMainHandItem()));
        helper.succeed();
    }

    private static void floor(GameTestHelper helper, Block block) {
        BlockPos.betweenClosed(1, 1, 1, 5, 1, 5).forEach(pos -> helper.setBlock(pos, block));
    }

    /** Stone, with a line of andesite that cuts off the last column. */
    private static void dividedFloor(GameTestHelper helper) {
        floor(helper, Blocks.STONE);
        BlockPos.betweenClosed(4, 1, 1, 4, 1, 5).forEach(pos -> helper.setBlock(pos, Blocks.ANDESITE));
    }

    private static Player exchanger(GameTestHelper helper, boolean fuzzy, boolean connected, ItemStack blocks) {
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        ItemStack tool = ModItems.TEXTURISER_GADGET.toStack();
        tool.set(ModDataComponents.AREA, 5);
        GadgetEnergy.set(tool, Config.toolCapacity());
        tool.set(ModDataComponents.FUZZY, fuzzy);
        tool.set(ModDataComponents.CONNECTED, connected);
        player.getInventory().setItem(0, tool);
        player.getInventory().setItem(1, blocks);
        return player;
    }

    private static void click(GameTestHelper helper, Player player, BlockPos pos) {
        BlockPos absolute = helper.absolutePos(pos);
        player.getMainHandItem().useOn(new UseOnContext(player, InteractionHand.MAIN_HAND,
                new BlockHitResult(Vec3.atCenterOf(absolute).relative(Direction.UP, 0.5), Direction.UP, absolute, false)));
        GadgetRun.finish(player); // exchanging normally takes a moment
    }

    private static int count(GameTestHelper helper, Block block) {
        int count = 0;
        for (BlockPos pos : BlockPos.betweenClosed(1, 1, 1, 5, 1, 5)) {
            if (helper.getBlockState(pos).is(block)) {
                count++;
            }
        }
        return count;
    }

    private static void assertCounts(GameTestHelper helper, int gold, int andesite, int stone) {
        assertEqual(helper, "gold blocks", gold, count(helper, Blocks.GOLD_BLOCK));
        assertEqual(helper, "andesite blocks", andesite, count(helper, Blocks.ANDESITE));
        assertEqual(helper, "stone blocks", stone, count(helper, Blocks.STONE));
    }

    private static void assertEqual(GameTestHelper helper, String what, int expected, int actual) {
        helper.assertTrue(expected == actual, what + ": expected " + expected + ", got " + actual);
    }
}
