package com.joshuaberry.palettegadgets.gametest;

import com.mojang.brigadier.exceptions.CommandSyntaxException;

import com.joshuaberry.palettegadgets.Config;
import com.joshuaberry.palettegadgets.PaletteGadgets;
import com.joshuaberry.palettegadgets.energy.GadgetEnergy;
import com.joshuaberry.palettegadgets.generator.CoalGeneratorBlock;
import com.joshuaberry.palettegadgets.generator.CoalGeneratorBlockEntity;
import com.joshuaberry.palettegadgets.generator.CoalGeneratorMenu;
import com.joshuaberry.palettegadgets.registry.ModBlocks;
import com.joshuaberry.palettegadgets.registry.ModItems;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.TagParser;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.TagValueInput;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.transfer.ResourceHandler;
import net.neoforged.neoforge.transfer.energy.EnergyHandler;
import net.neoforged.neoforge.transfer.item.ItemResource;
import net.neoforged.neoforge.transfer.item.ItemUtil;
import net.neoforged.neoforge.transfer.transaction.Transaction;

public final class CoalGeneratorGameTests {
    private static final BlockPos POS = new BlockPos(3, 1, 3);
    private static final int FUEL = 0;
    private static final int CHARGE = 1;

    /** Chunks save the ids of blocks and block entities, so both have to be recognised for old worlds to keep theirs. */
    @GameTest
    public static void generatorsFromBeforeTheRenameAreKept(GameTestHelper helper) throws CommandSyntaxException {
        BlockState state = BlockState.CODEC.parse(NbtOps.INSTANCE,
                TagParser.parseCompoundFully("{Name:'builderstools:coal_generator',Properties:{lit:'true'}}")).getOrThrow();
        helper.assertTrue(state.is(ModBlocks.COAL_GENERATOR.get()) && state.getValue(CoalGeneratorBlock.LIT), "Got " + state);
        BlockEntity loaded = BlockEntity.loadStatic(BlockPos.ZERO, state,
                TagParser.parseCompoundFully("{id:'builderstools:coal_generator'}"), helper.getLevel().registryAccess());
        helper.assertTrue(loaded instanceof CoalGeneratorBlockEntity, "Got " + loaded);
        helper.succeed();
    }

    @GameTest
    public static void burnsCoalAndChargesATool(GameTestHelper helper) {
        CoalGeneratorBlockEntity generator = place(helper);
        put(helper, generator.items(), FUEL, new ItemStack(Items.COAL, 2));
        put(helper, generator.items(), CHARGE, ModItems.TEXTURISER_GADGET.toStack());

        helper.runAfterDelay(20, () -> {
            int charged = GadgetEnergy.get(ItemUtil.getStack(generator.items(), CHARGE));
            // Allow a tick or two either way, depending on when in the tick the test runs.
            helper.assertTrue(Math.abs(charged - 20 * Config.generatorOutput()) <= 2 * Config.generatorOutput(), "Charged " + charged);
            helper.assertTrue(ItemUtil.getStack(generator.items(), FUEL).getCount() == 1, "Should burn one coal at a time");
            helper.assertBlockProperty(POS, CoalGeneratorBlock.LIT, true);
            helper.succeed();
        });
    }

    @GameTest
    public static void savesAndLoads(GameTestHelper helper) {
        CoalGeneratorBlockEntity generator = place(helper);
        put(helper, generator.items(), FUEL, new ItemStack(Items.COAL, 5));
        helper.runAfterDelay(10, () -> {
            var registries = helper.getLevel().registryAccess();
            var copy = new CoalGeneratorBlockEntity(generator.getBlockPos(), generator.getBlockState());
            copy.loadWithComponents(TagValueInput.create(ProblemReporter.DISCARDING, registries, generator.saveWithoutMetadata(registries)));
            helper.assertTrue(copy.energy().getAmountAsInt() > 0
                    && copy.energy().getAmountAsInt() == generator.energy().getAmountAsInt(), "Power was not saved");
            helper.assertTrue(ItemUtil.getStack(copy.items(), FUEL).getCount() == 4, "Fuel was not saved");
            helper.succeed();
        });
    }

    /** From before NeoForge changed how it saves items. */
    @GameTest
    public static void loadsGeneratorsFromMinecraft1211(GameTestHelper helper) throws CommandSyntaxException {
        BlockEntity loaded = BlockEntity.loadStatic(BlockPos.ZERO, ModBlocks.COAL_GENERATOR.get().defaultBlockState(), TagParser.parseCompoundFully(
                "{id:'palettegadgets:coal_generator',energy:4321,burn_left:7,burn_total:1600,items:{Size:2,Items:["
                        + "{Slot:0,id:'minecraft:coal',count:5},{Slot:1,id:'palettegadgets:ring_gadget',count:1,components:{'palettegadgets:energy':99}}]}}"),
                helper.getLevel().registryAccess());
        var generator = (CoalGeneratorBlockEntity) loaded;
        helper.assertTrue(generator.energy().getAmountAsInt() == 4321, "Lost the power");
        helper.assertTrue(ItemStack.matches(ItemUtil.getStack(generator.items(), FUEL), new ItemStack(Items.COAL, 5)), "Lost the fuel");
        ItemStack tool = ItemUtil.getStack(generator.items(), CHARGE);
        helper.assertTrue(tool.is(ModItems.RING_GADGET.get()) && GadgetEnergy.get(tool) == 99, "Lost the gadget");
        helper.succeed();
    }

    @GameTest
    public static void slotsOnlyTakeWhatBelongs(GameTestHelper helper) {
        ResourceHandler<ItemResource> items = place(helper).items();
        helper.assertTrue(items.isValid(FUEL, ItemResource.of(new ItemStack(Items.CHARCOAL))), "Should take charcoal");
        helper.assertTrue(items.isValid(FUEL, ItemResource.of(new ItemStack(Items.COAL_BLOCK))), "Should take coal blocks");
        helper.assertTrue(!items.isValid(FUEL, ItemResource.of(new ItemStack(Items.OAK_PLANKS))), "Should not take planks");
        helper.assertTrue(items.isValid(CHARGE, ItemResource.of(ModItems.RING_GADGET.toStack())), "Should take tools");
        helper.assertTrue(!items.isValid(CHARGE, ItemResource.of(new ItemStack(Items.COAL))), "Should not charge coal");
        helper.succeed();
    }

    /** What pipes and cables of other mods see. */
    @GameTest
    public static void pipesCanAddFuelAndCablesCanTakePower(GameTestHelper helper) {
        CoalGeneratorBlockEntity generator = place(helper);
        BlockPos pos = generator.getBlockPos();
        ResourceHandler<ItemResource> pipe = helper.getLevel().getCapability(Capabilities.Item.BLOCK, pos, Direction.UP);
        helper.assertTrue(pipe.size() == 1, "Pipes should only see the fuel slot");
        put(helper, pipe, 0, new ItemStack(Items.COAL, 3));
        try (Transaction transaction = Transaction.openRoot()) {
            helper.assertTrue(pipe.extract(ItemResource.of(Items.COAL), 1, transaction) == 0, "Pipes must not take fuel out");
        }

        EnergyHandler cable = helper.getLevel().getCapability(Capabilities.Energy.BLOCK, pos, Direction.UP);
        helper.runAfterDelay(5, () -> {
            try (Transaction transaction = Transaction.openRoot()) {
                helper.assertTrue(cable.extract(100, transaction) == 100, "No power to take");
                helper.assertTrue(cable.insert(100, transaction) == 0, "Should not accept power");
            }
            helper.succeed();
        });
    }

    @GameTest
    public static void breakingItDropsTheContents(GameTestHelper helper) {
        CoalGeneratorBlockEntity generator = place(helper);
        put(helper, generator.items(), CHARGE, ModItems.TEXTURISER_GADGET.toStack());
        helper.setBlock(POS, Blocks.AIR);
        helper.assertItemEntityPresent(ModItems.TEXTURISER_GADGET.get(), POS, 2);
        helper.succeed();
    }

    @GameTest
    public static void dropsItselfWhenMined(GameTestHelper helper) {
        CoalGeneratorBlockEntity generator = place(helper);
        var drops = Block.getDrops(generator.getBlockState(), helper.getLevel(), generator.getBlockPos(), generator);
        helper.assertTrue(drops.size() == 1 && drops.getFirst().is(ModItems.COAL_GENERATOR.get()), "Dropped " + drops);
        helper.assertTrue(new ItemStack(Items.WOODEN_PICKAXE).isCorrectToolForDrops(generator.getBlockState()), "Pickaxes should mine it");
        helper.succeed();
    }

    @GameTest
    public static void shiftClickSortsItemsIntoTheRightSlots(GameTestHelper helper) {
        CoalGeneratorBlockEntity generator = place(helper);
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        player.getInventory().setItem(0, new ItemStack(Items.COAL, 10));
        player.getInventory().setItem(1, ModItems.RING_GADGET.toStack());
        player.getInventory().setItem(2, new ItemStack(Items.DIRT, 10));
        var menu = (CoalGeneratorMenu) generator.createMenu(1, player.getInventory(), player);
        int hotbar = 2 + 27; // the generator's slots, then the main inventory
        for (int i = 0; i < 3; i++) {
            menu.quickMoveStack(player, hotbar + i);
        }
        helper.assertTrue(ItemUtil.getStack(generator.items(), FUEL).getCount() == 10, "Coal not moved");
        helper.assertTrue(ItemUtil.getStack(generator.items(), CHARGE).is(ModItems.RING_GADGET.get()), "Tool not moved");
        helper.assertTrue(player.getInventory().getItem(2).getCount() == 10, "Dirt should stay");
        helper.succeed();
    }

    private static void put(GameTestHelper helper, ResourceHandler<ItemResource> items, int slot, ItemStack stack) {
        helper.assertTrue(ItemUtil.insertItemReturnRemaining(items, slot, stack, false, null).isEmpty(), "Not accepted: " + stack);
    }

    private static CoalGeneratorBlockEntity place(GameTestHelper helper) {
        helper.setBlock(POS, ModBlocks.COAL_GENERATOR.get());
        return helper.getBlockEntity(POS, CoalGeneratorBlockEntity.class);
    }
}
