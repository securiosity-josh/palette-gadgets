package com.joshuaberry.palettegadgets.gametest;

import java.util.HashSet;
import java.util.Set;
import java.util.function.Consumer;

import com.joshuaberry.palettegadgets.Config;
import com.joshuaberry.palettegadgets.PaletteGadgets;
import com.joshuaberry.palettegadgets.energy.GadgetEnergy;
import com.joshuaberry.palettegadgets.item.GadgetRun;
import com.joshuaberry.palettegadgets.item.GadgetSettings;
import com.joshuaberry.palettegadgets.item.PaletteGadgetItem;
import com.joshuaberry.palettegadgets.item.RingGadgetItem;
import com.joshuaberry.palettegadgets.item.RingSettings;
import com.joshuaberry.palettegadgets.registry.ModDataComponents;
import com.joshuaberry.palettegadgets.registry.ModItems;
import com.joshuaberry.palettegadgets.undo.UndoHistory;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.GlobalPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** The Ring Gadget in a real world. The circle itself is covered by the unit tests. */
@GameTestHolder(PaletteGadgets.MOD_ID)
@PrefixGameTestTemplate(false)
public final class RingGadgetGameTests {
    private static final BlockPos CENTER = new BlockPos(3, 1, 3);
    private static final RingSettings RING = new RingSettings(7, 1, 1, false);
    /** A solid 3x3. */
    private static final RingSettings DISC = new RingSettings(3, 2, 1, false);
    private static final int RING_BLOCKS = RING.shape().positions(BlockPos.ZERO, 1).size();

    @GameTest(template = "empty")
    public static void buildsAroundTheCenterWhereverYouClick(GameTestHelper helper) {
        helper.setBlock(CENTER, Blocks.GOLD_BLOCK);
        helper.setBlock(0, 5, 0, Blocks.STONE);
        Player player = holding(helper, RING.withHeight(3), new ItemStack(Items.DIRT, 64), new ItemStack(Items.DIRT, 64));
        player.setShiftKeyDown(true);
        click(helper, player, CENTER);
        player.setShiftKeyDown(false);
        ItemStack tool = player.getMainHandItem();
        helper.assertTrue(helper.absolutePos(CENTER).equals(RingGadgetItem.center(helper.getLevel(), tool).orElse(null)), "Center not set");
        helper.assertTrue(GadgetSettings.of(tool).random() && !tool.has(ModDataComponents.SELECTED_BLOCK), "Must not pick a block too");
        assertCount(helper, "placed while setting the center", 0, positionsOf(helper, Blocks.DIRT).size());

        click(helper, player, new BlockPos(0, 5, 0));
        assertRing(helper, RING.withHeight(3), Blocks.DIRT);
        helper.assertBlockPresent(Blocks.GOLD_BLOCK, CENTER);
        assertCount(helper, "dirt left", 128 - 3 * RING_BLOCKS, player.getInventory().countItem(Items.DIRT));
        assertCount(helper, "power used", 3 * RING_BLOCKS * Config.buildCost(), Config.toolCapacity() - GadgetEnergy.get(tool));

        UndoHistory.undoLast(player);
        assertCount(helper, "after undo", 0, positionsOf(helper, Blocks.DIRT).size());
        assertCount(helper, "dirt after undo", 128, player.getInventory().countItem(Items.DIRT));
        helper.succeed();
    }

    /** Pointing at nothing goes through a different method of the item than clicking a block. */
    @GameTest(template = "empty", skyAccess = true)
    public static void worksWhenPointingAtTheSky(GameTestHelper helper) {
        Player player = holding(helper, RING, new ItemStack(Items.DIRT, 64));
        setCenter(helper, player);
        player.setXRot(-90);
        player.getMainHandItem().use(helper.getLevel(), player, InteractionHand.MAIN_HAND);
        GadgetRun.finish(player);
        assertRing(helper, RING, Blocks.DIRT);

        // Sneaking there must not move the center into the sky.
        player.setShiftKeyDown(true);
        player.getMainHandItem().use(helper.getLevel(), player, InteractionHand.MAIN_HAND);
        helper.assertTrue(helper.absolutePos(CENTER).equals(
                RingGadgetItem.center(helper.getLevel(), player.getMainHandItem()).orElse(null)), "Center moved");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void needsEveryBlockBeforeStarting(GameTestHelper helper) {
        Player player = holding(helper, RING, new ItemStack(Items.DIRT, RING_BLOCKS - 1));
        setCenter(helper, player);
        click(helper, player, CENTER);
        assertCount(helper, "placed with one too few", 0, positionsOf(helper, Blocks.DIRT).size());
        assertCount(helper, "dirt kept", RING_BLOCKS - 1, player.getInventory().countItem(Items.DIRT));

        player.getInventory().setItem(1, new ItemStack(Items.DIRT, RING_BLOCKS));
        click(helper, player, CENTER);
        assertRing(helper, RING, Blocks.DIRT);
        assertCount(helper, "dirt left", 0, player.getInventory().countItem(Items.DIRT));
        helper.succeed();
    }

    /** With a locked mix, having enough blocks in total isn't enough: there must be enough of each. */
    @GameTest(template = "empty")
    public static void lockedPatternNeedsEnoughOfEachBlock(GameTestHelper helper) {
        Player player = holding(helper, RING, new ItemStack(Items.STONE, 64), new ItemStack(Items.DIRT, 64));
        setCenter(helper, player);
        ItemStack tool = player.getMainHandItem();
        PaletteGadgetItem.applySettings(player, tool, GadgetSettings.of(tool).withLocked(true));
        player.getInventory().setItem(2, new ItemStack(Items.DIRT, 1));
        click(helper, player, CENTER);
        assertCount(helper, "stone placed", 0, positionsOf(helper, Blocks.STONE).size());
        assertCount(helper, "dirt placed", 0, positionsOf(helper, Blocks.DIRT).size());

        // The rest may be anywhere in the inventory.
        player.getInventory().setItem(20, new ItemStack(Items.DIRT, 63));
        click(helper, player, CENTER);
        assertCount(helper, "placed", RING_BLOCKS, positionsOf(helper, Blocks.STONE).size() + positionsOf(helper, Blocks.DIRT).size());
        assertCount(helper, "blocks left", 128 - RING_BLOCKS,
                player.getInventory().countItem(Items.STONE) + player.getInventory().countItem(Items.DIRT));
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void needsThePowerBeforeStarting(GameTestHelper helper) {
        Player player = holding(helper, RING, new ItemStack(Items.DIRT, 64));
        setCenter(helper, player);
        GadgetEnergy.set(player.getMainHandItem(), RING_BLOCKS * Config.buildCost() - 1);
        click(helper, player, CENTER);
        assertCount(helper, "placed", 0, positionsOf(helper, Blocks.DIRT).size());
        GadgetEnergy.set(player.getMainHandItem(), RING_BLOCKS * Config.buildCost());
        click(helper, player, CENTER);
        assertRing(helper, RING, Blocks.DIRT);
        helper.succeed();
    }

    /** Uses the block picked with the pick block key, which on this tool replaces sneak + right-click. */
    @GameTest(template = "empty")
    public static void usesThePickedBlock(GameTestHelper helper) {
        helper.setBlock(CENTER, Blocks.GOLD_BLOCK);
        Player player = holding(helper, RING, new ItemStack(Items.DIRT, 64));
        player.getInventory().setItem(20, new ItemStack(Items.GOLD_BLOCK, 64));
        setCenter(helper, player);
        player.setXRot(90); // looking down at the center block
        PaletteGadgetItem.selectAimedBlock(player, player.getMainHandItem());
        click(helper, player, CENTER);
        assertCount(helper, "gold", RING_BLOCKS + 1, positionsOf(helper, Blocks.GOLD_BLOCK).size());
        assertCount(helper, "dirt", 0, positionsOf(helper, Blocks.DIRT).size());
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void exchangesTheClickedTypeInTheRing(GameTestHelper helper) {
        BlockPos.betweenClosed(0, 1, 0, 6, 1, 6).forEach(pos -> helper.setBlock(pos, Blocks.STONE));
        // Two of the ring's blocks, which split it into a short and a long part.
        helper.setBlock(3, 1, 0, Blocks.ANDESITE);
        helper.setBlock(0, 1, 3, Blocks.ANDESITE);
        Player player = holding(helper, RING.withExchange(true), new ItemStack(Items.DIRT, 64));
        setCenter(helper, player);

        click(helper, player, CENTER);
        assertCount(helper, "swapped", RING_BLOCKS - 2, positionsOf(helper, Blocks.DIRT).size());
        assertCount(helper, "drops", RING_BLOCKS - 2, player.getInventory().countItem(Items.COBBLESTONE));
        UndoHistory.undoLast(player);

        ItemStack tool = player.getMainHandItem();
        tool.set(ModDataComponents.CONNECTED, true);
        click(helper, player, new BlockPos(4, 1, 0));
        int longPart = positionsOf(helper, Blocks.DIRT).size();
        UndoHistory.undoLast(player);
        click(helper, player, new BlockPos(2, 1, 0));
        int shortPart = positionsOf(helper, Blocks.DIRT).size();
        UndoHistory.undoLast(player);
        helper.assertTrue(shortPart > 0 && shortPart < longPart, "Got parts of " + shortPart + " and " + longPart);
        assertCount(helper, "both parts", RING_BLOCKS - 2, shortPart + longPart);

        tool.set(ModDataComponents.CONNECTED, false);
        tool.set(ModDataComponents.FUZZY, true);
        click(helper, player, CENTER);
        assertRing(helper, RING, Blocks.DIRT);
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void refusesWithoutAReachableCenter(GameTestHelper helper) {
        helper.setBlock(CENTER, Blocks.STONE);
        Player player = holding(helper, RING, new ItemStack(Items.DIRT, 64));
        ItemStack tool = player.getMainHandItem();
        click(helper, player, CENTER); // no center yet
        tool.set(ModDataComponents.RING_CENTER, GlobalPos.of(Level.NETHER, helper.absolutePos(CENTER)));
        click(helper, player, CENTER);
        setCenter(helper, player);
        player.moveTo(player.getX() + Config.toolRange() + RING.diameter(), player.getY(), player.getZ());
        click(helper, player, CENTER);
        assertCount(helper, "placed", 0, positionsOf(helper, Blocks.DIRT).size());
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void replacesGrassButNotSolidBlocks(GameTestHelper helper) {
        helper.setBlock(CENTER, Blocks.SHORT_GRASS);
        helper.setBlock(CENTER.east(), Blocks.GOLD_BLOCK);
        helper.setBlock(CENTER.west(), Blocks.STONE_SLAB);
        Player player = holding(helper, DISC, new ItemStack(Items.STONE_SLAB, 64));
        setCenter(helper, player);
        click(helper, player, CENTER);

        helper.assertBlockPresent(Blocks.STONE_SLAB, CENTER);
        helper.assertBlockPresent(Blocks.GOLD_BLOCK, CENTER.east());
        // The slab that was there must not become a double slab.
        assertCount(helper, "items left", 64 - 7, player.getInventory().countItem(Items.STONE_SLAB));
        helper.succeed();
    }

    /** Acts like a claim mod protecting one block: that block must be refunded and the rest still placed. */
    @GameTest(template = "empty")
    public static void cancelledPlacementIsRefunded(GameTestHelper helper) {
        Player player = holding(helper, DISC, new ItemStack(Items.STONE, 9));
        setCenter(helper, player);
        BlockPos claimed = helper.absolutePos(CENTER.east());
        Consumer<BlockEvent.EntityPlaceEvent> claim = event -> {
            if (event.getPos().equals(claimed)) {
                event.setCanceled(true);
            }
        };
        NeoForge.EVENT_BUS.addListener(BlockEvent.EntityPlaceEvent.class, claim);
        try {
            click(helper, player, CENTER);
        } finally {
            NeoForge.EVENT_BUS.unregister(claim);
        }
        helper.assertBlockPresent(Blocks.AIR, CENTER.east());
        assertCount(helper, "blocks placed", 8, positionsOf(helper, Blocks.STONE).size());
        assertCount(helper, "items left", 1, player.getInventory().countItem(Items.STONE));
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void settingsAndCenterSurviveSaving(GameTestHelper helper) {
        ItemStack tool = ModItems.RING_GADGET.toStack();
        helper.assertTrue(!GadgetSettings.of(tool).connected(), "Connected should start off");
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        RingSettings ring = new RingSettings(31, 4, 12, true);
        PaletteGadgetItem.applySettings(player, tool, GadgetSettings.of(tool).withRing(ring));
        tool.set(ModDataComponents.RING_CENTER, GlobalPos.of(Level.NETHER, new BlockPos(1, -2, 3)));
        var registries = helper.getLevel().registryAccess();
        ItemStack loaded = ItemStack.parse(registries, tool.save(registries)).orElse(ItemStack.EMPTY);
        helper.assertTrue(ItemStack.matches(tool, loaded) && GadgetSettings.of(loaded).ring().equals(ring), "Got " + loaded.getComponents());
        helper.succeed();
    }

    /** A player next to the center, with the tool in the first slot and the blocks after it. */
    private static Player holding(GameTestHelper helper, RingSettings ring, ItemStack... blocks) {
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        Vec3 stand = Vec3.atBottomCenterOf(helper.absolutePos(CENTER.above()));
        player.moveTo(stand.x, stand.y, stand.z, 0, 0);
        ItemStack tool = ModItems.RING_GADGET.toStack();
        GadgetEnergy.set(tool, Config.toolCapacity());
        tool.set(ModDataComponents.RING, ring);
        player.getInventory().setItem(0, tool);
        for (int i = 0; i < blocks.length; i++) {
            player.getInventory().setItem(i + 1, blocks[i]);
        }
        return player;
    }

    private static void setCenter(GameTestHelper helper, Player player) {
        player.getMainHandItem().set(ModDataComponents.RING_CENTER,
                GlobalPos.of(helper.getLevel().dimension(), helper.absolutePos(CENTER)));
    }

    private static void click(GameTestHelper helper, Player player, BlockPos pos) {
        BlockPos absolute = helper.absolutePos(pos);
        player.getMainHandItem().useOn(new UseOnContext(player, InteractionHand.MAIN_HAND,
                new BlockHitResult(Vec3.atCenterOf(absolute).add(0, 0.5, 0), Direction.UP, absolute, false)));
        GadgetRun.finish(player);
    }

    private static Set<BlockPos> positionsOf(GameTestHelper helper, Block block) {
        Set<BlockPos> found = new HashSet<>();
        for (BlockPos pos : BlockPos.betweenClosed(0, 0, 0, 6, 6, 6)) {
            if (helper.getBlockState(pos).is(block)) {
                found.add(pos.immutable());
            }
        }
        return found;
    }

    private static void assertRing(GameTestHelper helper, RingSettings ring, Block block) {
        Set<BlockPos> expected = new HashSet<>(ring.shape().positions(CENTER, ring.height()));
        Set<BlockPos> actual = positionsOf(helper, block);
        helper.assertTrue(expected.equals(actual), "Expected " + expected + ", got " + actual);
    }

    private static void assertCount(GameTestHelper helper, String what, int expected, int actual) {
        helper.assertTrue(expected == actual, what + ": expected " + expected + ", got " + actual);
    }
}
