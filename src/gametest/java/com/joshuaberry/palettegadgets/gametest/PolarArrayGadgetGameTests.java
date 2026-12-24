package com.joshuaberry.palettegadgets.gametest;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Consumer;

import com.joshuaberry.palettegadgets.Config;
import com.joshuaberry.palettegadgets.PaletteGadgets;
import com.joshuaberry.palettegadgets.energy.GadgetEnergy;
import com.joshuaberry.palettegadgets.item.AnchoredGadgetItem;
import com.joshuaberry.palettegadgets.item.ArraySettings;
import com.joshuaberry.palettegadgets.item.CapturedRegion;
import com.joshuaberry.palettegadgets.item.GadgetRun;
import com.joshuaberry.palettegadgets.item.GadgetSettings;
import com.joshuaberry.palettegadgets.item.PaletteGadgetItem;
import com.joshuaberry.palettegadgets.placement.CopiedBlocks;
import com.joshuaberry.palettegadgets.registry.ModDataComponents;
import com.joshuaberry.palettegadgets.registry.ModItems;
import com.joshuaberry.palettegadgets.undo.UndoHistory;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DoorHingeSide;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.block.state.properties.Half;
import net.minecraft.world.level.block.state.properties.SlabType;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** The Polar Array Gadget in a real world. The turning and gap filling are covered by the unit tests. */
@GameTestHolder(PaletteGadgets.MOD_ID)
@PrefixGameTestTemplate(false)
public final class PolarArrayGadgetGameTests {
    private static final BlockPos CENTER = new BlockPos(3, 1, 3);
    /** Room for a region north of the center, whose quarter turns don't overlap. */
    private static final BlockPos CORNER_1 = new BlockPos(2, 1, 0);
    private static final BlockPos CORNER_2 = new BlockPos(4, 3, 1);

    /** One of everything that is hard to turn, and a chest with diamonds that must be left out. */
    private static void buildSource(GameTestHelper helper) {
        helper.setBlock(3, 1, 0, Blocks.STONE);
        helper.setBlock(3, 1, 1, Blocks.STONE);
        helper.setBlock(3, 2, 1, Blocks.STONE);
        helper.setBlock(new BlockPos(4, 1, 1), Blocks.OAK_LOG.defaultBlockState().setValue(BlockStateProperties.AXIS, Direction.Axis.X));
        helper.setBlock(new BlockPos(2, 1, 0), Blocks.STONE_SLAB.defaultBlockState().setValue(BlockStateProperties.SLAB_TYPE, SlabType.DOUBLE));
        helper.setBlock(new BlockPos(2, 1, 1), Blocks.OAK_STAIRS.defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.EAST));
        helper.setBlock(new BlockPos(4, 2, 1), Blocks.OAK_STAIRS.defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.WEST)
                .setValue(BlockStateProperties.HALF, Half.TOP));
        BlockState door = Blocks.OAK_DOOR.defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.SOUTH)
                .setValue(BlockStateProperties.DOOR_HINGE, DoorHingeSide.RIGHT);
        helper.getLevel().setBlock(helper.absolutePos(new BlockPos(3, 2, 0)), door, Block.UPDATE_CLIENTS);
        helper.getLevel().setBlock(helper.absolutePos(new BlockPos(3, 3, 0)), door.setValue(BlockStateProperties.DOUBLE_BLOCK_HALF, DoubleBlockHalf.UPPER), Block.UPDATE_CLIENTS);
        helper.setBlock(new BlockPos(2, 2, 1), Blocks.WALL_TORCH.defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.WEST));
        helper.setBlock(2, 2, 0, Blocks.OAK_FENCE);
        helper.setBlock(4, 1, 0, Blocks.CHEST);
        ((ChestBlockEntity) helper.getBlockEntity(new BlockPos(4, 1, 0))).setItem(0, new ItemStack(Items.DIAMOND, 64));
    }

    /** What one copy of it takes. */
    private static ItemStack[] itemsFor(int copies) {
        return new ItemStack[] {new ItemStack(Items.STONE, 3 * copies), new ItemStack(Items.OAK_LOG, copies), new ItemStack(Items.STONE_SLAB, 2 * copies),
                new ItemStack(Items.OAK_STAIRS, 2 * copies), new ItemStack(Items.OAK_DOOR, copies), new ItemStack(Items.TORCH, copies),
                new ItemStack(Items.OAK_FENCE, copies), new ItemStack(Items.CHEST, 8)};
    }

    private static BlockPos turn(BlockPos pos, Rotation rotation) {
        return pos.subtract(CENTER).rotate(rotation).offset(CENTER);
    }

    @GameTest(template = "empty")
    public static void quarterTurnsArePerfectAndCostEveryItem(GameTestHelper helper) {
        buildSource(helper);
        Player player = holding(helper, ArraySettings.DEFAULT, itemsFor(3));
        select(helper, player, CORNER_1, CORNER_2);
        click(helper, player, CENTER);
        for (Rotation rotation : List.of(Rotation.CLOCKWISE_90, Rotation.CLOCKWISE_180, Rotation.COUNTERCLOCKWISE_90)) {
            for (BlockPos pos : BlockPos.betweenClosed(CORNER_1, CORNER_2)) {
                BlockState original = helper.getBlockState(pos);
                BlockState expected = original.is(Blocks.CHEST) ? Blocks.AIR.defaultBlockState() : original.rotate(rotation);
                BlockState copy = helper.getBlockState(turn(pos, rotation));
                helper.assertTrue(copy == expected, rotation + " of " + pos.toShortString() + ": expected " + expected + ", got " + copy);
            }
        }
        for (ItemStack item : itemsFor(3)) {
            assertCount(helper, item.getItem() + " left", item.is(Items.CHEST) ? 8 : 0, player.getInventory().countItem(item.getItem()));
        }
        assertCount(helper, "power used", 3 * 10 * Config.buildCost(), Config.toolCapacity() - GadgetEnergy.get(player.getMainHandItem()));

        UndoHistory.undoLast(player);
        for (BlockPos pos : BlockPos.betweenClosed(0, 1, 2, 6, 4, 6)) {
            helper.assertTrue(helper.getBlockState(pos).isAir(), "Left after undo at " + pos.toShortString() + ": " + helper.getBlockState(pos));
        }
        for (ItemStack item : itemsFor(3)) {
            assertCount(helper, item.getItem() + " after undo", item.getCount(), player.getInventory().countItem(item.getItem()));
        }
        assertCount(helper, "dropped items", 0, helper.getLevel().getEntitiesOfClass(ItemEntity.class, new AABB(helper.absolutePos(CENTER)).inflate(5)).size());
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void needsEveryItemBeforeStarting(GameTestHelper helper) {
        helper.setBlock(new BlockPos(3, 1, 0), Blocks.STONE_SLAB.defaultBlockState().setValue(BlockStateProperties.SLAB_TYPE, SlabType.DOUBLE));
        Player player = holding(helper, ArraySettings.DEFAULT, new ItemStack(Items.STONE_SLAB, 5));
        select(helper, player, CORNER_1, CORNER_2);
        click(helper, player, CENTER);
        assertCount(helper, "slabs kept, one too few", 5, player.getInventory().countItem(Items.STONE_SLAB));
        helper.assertBlockPresent(Blocks.AIR, turn(new BlockPos(3, 1, 0), Rotation.CLOCKWISE_90));

        player.getInventory().setItem(20, new ItemStack(Items.STONE_SLAB, 1)); // anywhere in the inventory
        click(helper, player, CENTER);
        assertCount(helper, "slabs left", 0, player.getInventory().countItem(Items.STONE_SLAB));
        helper.assertBlockPresent(Blocks.STONE_SLAB, turn(new BlockPos(3, 1, 0), Rotation.CLOCKWISE_90));
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void neverKeepsWhatAChestHolds(GameTestHelper helper) {
        buildSource(helper);
        Player player = holding(helper, ArraySettings.DEFAULT);
        select(helper, player, CORNER_1, CORNER_2);
        CapturedRegion source = player.getMainHandItem().get(ModDataComponents.ARRAY_SOURCE);
        helper.assertTrue(source != null && source.blocks().values().stream().noneMatch(state -> state.is(Blocks.CHEST)), "Copied the chest");
        String saved = player.getMainHandItem().save(helper.getLevel().registryAccess()).toString();
        helper.assertTrue(!saved.contains("diamond") && !saved.contains("chest"), "Saved on the gadget: " + saved);
        helper.succeed();
    }

    /**
     * Goes through every state of every block there is, and copies it. Breaking the copy must never give more of that item than it cost, with any
     * tool. Otherwise copying and breaking would multiply items.
     */
    @GameTest(template = "empty")
    public static void noBlockGivesMoreThanItCost(GameTestHelper helper) {
        BlockPos pos = helper.absolutePos(CENTER);
        for (Block block : BuiltInRegistries.BLOCK) {
            block.getStateDefinition().getPossibleStates().stream().map(CopiedBlocks::clean).flatMap(Optional::stream).distinct().forEach(copy -> {
                helper.assertTrue(!copy.hasBlockEntity(), "Stores something: " + copy);
                helper.assertTrue(CopiedBlocks.clean(copy).equals(Optional.of(copy)), "Changes when copied again: " + copy);
                for (ItemStack breakWith : List.of(new ItemStack(Items.NETHERITE_PICKAXE), new ItemStack(Items.SHEARS))) {
                    int dropped = Block.getDrops(copy, helper.getLevel(), pos, null, null, breakWith).stream()
                            .filter(drop -> drop.is(block.asItem())).mapToInt(ItemStack::getCount).sum();
                    helper.assertTrue(dropped <= CopiedBlocks.cost(copy), copy + " costs " + CopiedBlocks.cost(copy) + " but gives " + dropped);
                }
            });
        }
        helper.assertTrue(CopiedBlocks.clean(Blocks.WHEAT.defaultBlockState().setValue(BlockStateProperties.AGE_7, 7))
                .equals(Optional.of(Blocks.WHEAT.defaultBlockState())), "Copied grown wheat");
        for (Block block : List.of(Blocks.CHEST, Blocks.WHITE_BED, Blocks.WATER, Blocks.WATER_CAULDRON, Blocks.BEDROCK, Blocks.PISTON_HEAD, Blocks.POWDER_SNOW, Blocks.AIR)) {
            helper.assertTrue(CopiedBlocks.clean(block.defaultBlockState()).isEmpty(), "Copied " + block);
        }
        helper.succeed();
    }

    /** With copies in between the quarter turns, both when placing and exchanging. */
    @GameTest(template = "empty")
    public static void previewIsExactlyWhatYouGet(GameTestHelper helper) {
        for (boolean exchange : List.of(false, true)) {
            for (int copies : List.of(8, 3, 5)) {
                String what = copies + " copies, " + (exchange ? "exchange" : "place");
                BlockPos.betweenClosed(0, 0, 0, 6, 6, 6).forEach(pos -> helper.setBlock(pos, exchange && pos.getY() < 4 ? Blocks.GLASS : Blocks.AIR));
                buildSource(helper);
                Player player = holding(helper, ArraySettings.DEFAULT.withCopies(copies).withExchange(exchange));
                player.getAbilities().instabuild = true;
                select(helper, player, CORNER_1, CORNER_2);
                ItemStack tool = player.getMainHandItem();
                AnchoredGadgetItem gadget = (AnchoredGadgetItem) tool.getItem();
                AnchoredGadgetItem.Forecast forecast = gadget.forecast(player, InteractionHand.MAIN_HAND, tool);
                helper.assertTrue(forecast.problem().isEmpty(), what + ": " + forecast.problem());
                Map<BlockPos, BlockState> expected = states(helper);
                Map<BlockPos, BlockState> preview = gadget.previewBlocks(player, InteractionHand.MAIN_HAND, tool, forecast.plan());
                helper.assertTrue(preview.size() > 10, what + ": only " + preview.size() + " in the preview");
                expected.putAll(preview);

                click(helper, player, CENTER);
                states(helper).forEach((pos, state) -> helper.assertTrue(state == expected.get(pos),
                        what + " at " + pos.toShortString() + ": showed " + expected.get(pos) + ", got " + state));
                helper.assertTrue(gadget.forecast(player, InteractionHand.MAIN_HAND, tool).blocks() == 0, what + ": still something to do");
            }
        }
        helper.succeed();
    }

    private static Map<BlockPos, BlockState> states(GameTestHelper helper) {
        Map<BlockPos, BlockState> states = new HashMap<>();
        BlockPos.betweenClosed(-1, 0, -1, 7, 6, 7).forEach(pos -> states.put(helper.absolutePos(pos), helper.getBlockState(pos)));
        return states;
    }

    @GameTest(template = "empty")
    public static void exchangingPaysAndGivesTheOldBlocks(GameTestHelper helper) {
        BlockPos.betweenClosed(0, 1, 0, 6, 1, 6).forEach(pos -> helper.setBlock(pos, Blocks.DIRT));
        helper.setBlock(new BlockPos(3, 1, 0), Blocks.OAK_LOG.defaultBlockState().setValue(BlockStateProperties.AXIS, Direction.Axis.Z));
        Player player = holding(helper, ArraySettings.DEFAULT.withExchange(true), new ItemStack(Items.OAK_LOG, 5));
        select(helper, player, new BlockPos(3, 1, 0), new BlockPos(3, 1, 0));
        click(helper, player, CENTER);
        helper.assertBlockProperty(new BlockPos(6, 1, 3), BlockStateProperties.AXIS, Direction.Axis.X);
        helper.assertBlockProperty(new BlockPos(3, 1, 6), BlockStateProperties.AXIS, Direction.Axis.Z);
        assertCount(helper, "logs left", 2, player.getInventory().countItem(Items.OAK_LOG));
        assertCount(helper, "dirt gained", 3, player.getInventory().countItem(Items.DIRT));
        click(helper, player, CENTER);
        assertCount(helper, "logs after a second click", 2, player.getInventory().countItem(Items.OAK_LOG));

        UndoHistory.undoLast(player);
        assertCount(helper, "logs after undo", 5, player.getInventory().countItem(Items.OAK_LOG));
        assertCount(helper, "dirt after undo", 0, player.getInventory().countItem(Items.DIRT));
        helper.assertBlockPresent(Blocks.DIRT, new BlockPos(6, 1, 3));
        helper.succeed();
    }

    /** Leaves count their distance to a log by themselves, which must not make them look wrong every time. */
    @GameTest(template = "empty")
    public static void finishedLeavesAreLeftAlone(GameTestHelper helper) {
        helper.setBlock(new BlockPos(3, 1, 0), Blocks.OAK_LEAVES.defaultBlockState().setValue(BlockStateProperties.DISTANCE, 2));
        for (BlockPos pos : List.of(new BlockPos(6, 1, 3), new BlockPos(3, 1, 6), new BlockPos(0, 1, 3))) {
            helper.setBlock(pos, Blocks.OAK_LEAVES.defaultBlockState().setValue(BlockStateProperties.DISTANCE, 4).setValue(BlockStateProperties.PERSISTENT, true));
        }
        Player player = holding(helper, ArraySettings.DEFAULT.withExchange(true), new ItemStack(Items.OAK_LEAVES, 9));
        select(helper, player, CORNER_1, CORNER_2);
        click(helper, player, CENTER);
        assertCount(helper, "leaves left", 9, player.getInventory().countItem(Items.OAK_LEAVES));
        helper.succeed();
    }

    /** Copies what was there when the center was set, and moves on from the corners to the center by itself. */
    @GameTest(template = "empty")
    public static void countsTheOriginalOnlyIfAsked(GameTestHelper helper) {
        helper.setBlock(3, 1, 0, Blocks.STONE);
        helper.setBlock(CENTER, Blocks.GOLD_BLOCK);
        Player player = holding(helper, new ArraySettings(2, 90, false, 0, false, false), new ItemStack(Items.STONE, 64));
        select(helper, player, new BlockPos(3, 1, 0), new BlockPos(3, 1, 0));
        helper.setBlock(3, 1, 0, Blocks.AIR);
        click(helper, player, CENTER);
        helper.assertBlockPresent(Blocks.STONE, new BlockPos(6, 1, 3)); // from 90 degrees
        helper.assertBlockPresent(Blocks.STONE, new BlockPos(0, 1, 3));
        helper.assertBlockPresent(Blocks.AIR, new BlockPos(3, 1, 0));
        assertCount(helper, "stone left", 62, player.getInventory().countItem(Items.STONE));

        PaletteGadgetItem.applySettings(player, player.getMainHandItem(), GadgetSettings.of(player.getMainHandItem()).withArray(ArraySettings.DEFAULT));
        click(helper, player, CENTER);
        helper.assertBlockPresent(Blocks.STONE, new BlockPos(3, 1, 6));
        helper.assertBlockPresent(Blocks.AIR, new BlockPos(3, 1, 0)); // the place of the original, which counts now
        helper.succeed();
    }

    /** Another mod protecting only where the upper half goes must not leave half a door, or take the item. */
    @GameTest(template = "empty")
    public static void protectedDoorsAreNotHalfPlaced(GameTestHelper helper) {
        buildSource(helper);
        Player player = holding(helper, ArraySettings.DEFAULT.withCopies(2), itemsFor(1));
        select(helper, player, CORNER_1, CORNER_2);
        BlockPos upper = helper.absolutePos(turn(new BlockPos(3, 3, 0), Rotation.CLOCKWISE_180));
        Consumer<BlockEvent.EntityPlaceEvent> protection = event -> {
            if (event.getPos().equals(upper)) {
                event.setCanceled(true);
            }
        };
        NeoForge.EVENT_BUS.addListener(BlockEvent.EntityPlaceEvent.class, protection);
        try {
            click(helper, player, CENTER);
        } finally {
            NeoForge.EVENT_BUS.unregister(protection);
        }
        assertCount(helper, "doors left", 1, player.getInventory().countItem(Items.OAK_DOOR));
        assertCount(helper, "logs left", 0, player.getInventory().countItem(Items.OAK_LOG));
        helper.assertTrue(helper.getLevel().getBlockState(upper).isAir() && helper.getLevel().getBlockState(upper.below()).isAir(), "Half a door");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void everythingSurvivesSaving(GameTestHelper helper) {
        buildSource(helper);
        Player player = holding(helper, new ArraySettings(8, 45, false, 12, true, true));
        select(helper, player, CORNER_1, CORNER_2);
        ItemStack tool = player.getMainHandItem();
        var registries = helper.getLevel().registryAccess();
        CompoundTag saved = (CompoundTag) tool.save(registries);
        ItemStack loaded = ItemStack.parse(registries, saved).orElse(ItemStack.EMPTY);
        helper.assertTrue(ItemStack.matches(tool, loaded), "Got " + loaded.getComponents());
        helper.assertTrue(loaded.get(ModDataComponents.ARRAY_SOURCE).blocks().equals(tool.get(ModDataComponents.ARRAY_SOURCE).blocks()), "Blocks changed");

        // A block from a mod that is gone becomes air, and the rest is kept.
        var blocks = saved.getCompound("components").getCompound("palettegadgets:array_source").getList("blocks", 8);
        for (int i = 0; i < blocks.size(); i++) {
            if (blocks.getString(i).startsWith("minecraft:oak_log")) {
                blocks.set(i, StringTag.valueOf("removed_mod:marble[axis=x]"));
            }
        }
        loaded = ItemStack.parse(registries, saved).orElse(ItemStack.EMPTY);
        CapturedRegion source = loaded.get(ModDataComponents.ARRAY_SOURCE);
        assertCount(helper, "blocks left without the log", tool.get(ModDataComponents.ARRAY_SOURCE).blocks().size() - 1, source == null ? 0 : source.blocks().size());
        helper.succeed();
    }

    /** A player next to the center, with the gadget in the first slot and the items after it. */
    private static Player holding(GameTestHelper helper, ArraySettings settings, ItemStack... items) {
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        Vec3 stand = Vec3.atBottomCenterOf(helper.absolutePos(CENTER.above()));
        player.moveTo(stand.x, stand.y, stand.z, 0, 0);
        ItemStack tool = ModItems.POLAR_ARRAY_GADGET.toStack();
        GadgetEnergy.set(tool, Config.toolCapacity());
        tool.set(ModDataComponents.ARRAY, settings.withSetCenter(false));
        player.getInventory().setItem(0, tool);
        for (int i = 0; i < items.length; i++) {
            player.getInventory().setItem(i + 1, items[i]);
        }
        return player;
    }

    /** Three clicks: both corners and then the center. */
    private static void select(GameTestHelper helper, Player player, BlockPos corner1, BlockPos corner2) {
        player.setShiftKeyDown(true);
        for (BlockPos pos : List.of(corner1, corner2, CENTER)) {
            click(helper, player, pos);
        }
        player.setShiftKeyDown(false);
        helper.assertTrue(player.getMainHandItem().has(ModDataComponents.ARRAY_SOURCE), "Nothing copied");
    }

    private static void click(GameTestHelper helper, Player player, BlockPos pos) {
        BlockPos absolute = helper.absolutePos(pos);
        player.getMainHandItem().useOn(new UseOnContext(player, InteractionHand.MAIN_HAND,
                new BlockHitResult(Vec3.atCenterOf(absolute).add(0, 0.5, 0), Direction.UP, absolute, false)));
        GadgetRun.finish(player);
    }

    private static void assertCount(GameTestHelper helper, String what, int expected, int actual) {
        helper.assertTrue(expected == actual, what + ": expected " + expected + ", got " + actual);
    }
}
