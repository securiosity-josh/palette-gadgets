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
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.TagParser;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.energy.IEnergyStorage;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.neoforged.neoforge.items.IItemHandler;

@GameTestHolder(PaletteGadgets.MOD_ID)
@PrefixGameTestTemplate(false)
public final class CoalGeneratorGameTests {
    private static final BlockPos POS = new BlockPos(3, 1, 3);
    private static final int FUEL = 0;
    private static final int CHARGE = 1;

    /** Chunks save the ids of blocks and block entities, so both have to be recognised for old worlds to keep theirs. */
    @GameTest(template = "empty")
    public static void generatorsFromBeforeTheRenameAreKept(GameTestHelper helper) throws CommandSyntaxException {
        BlockState state = BlockState.CODEC.parse(NbtOps.INSTANCE,
                TagParser.parseTag("{Name:'builderstools:coal_generator',Properties:{lit:'true'}}")).getOrThrow();
        helper.assertTrue(state.is(ModBlocks.COAL_GENERATOR.get()) && state.getValue(CoalGeneratorBlock.LIT), "Got " + state);
        BlockEntity loaded = BlockEntity.loadStatic(BlockPos.ZERO, state,
                TagParser.parseTag("{id:'builderstools:coal_generator'}"), helper.getLevel().registryAccess());
        helper.assertTrue(loaded instanceof CoalGeneratorBlockEntity, "Got " + loaded);
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void burnsCoalAndChargesATool(GameTestHelper helper) {
        CoalGeneratorBlockEntity generator = place(helper);
        generator.items().insertItem(FUEL, new ItemStack(Items.COAL, 2), false);
        generator.items().insertItem(CHARGE, ModItems.TEXTURISER_GADGET.toStack(), false);

        helper.runAfterDelay(20, () -> {
            int charged = GadgetEnergy.get(generator.items().getStackInSlot(CHARGE));
            // Allow a tick or two either way, depending on when in the tick the test runs.
            helper.assertTrue(Math.abs(charged - 20 * Config.generatorOutput()) <= 2 * Config.generatorOutput(), "Charged " + charged);
            helper.assertTrue(generator.items().getStackInSlot(FUEL).getCount() == 1, "Should burn one coal at a time");
            helper.assertBlockProperty(POS, CoalGeneratorBlock.LIT, true);
            helper.succeed();
        });
    }

    @GameTest(template = "empty")
    public static void savesAndLoads(GameTestHelper helper) {
        CoalGeneratorBlockEntity generator = place(helper);
        generator.items().insertItem(FUEL, new ItemStack(Items.COAL, 5), false);
        helper.runAfterDelay(10, () -> {
            var registries = helper.getLevel().registryAccess();
            var copy = new CoalGeneratorBlockEntity(generator.getBlockPos(), generator.getBlockState());
            copy.loadWithComponents(generator.saveWithoutMetadata(registries), registries);
            helper.assertTrue(copy.energy().getEnergyStored() > 0
                    && copy.energy().getEnergyStored() == generator.energy().getEnergyStored(), "Power was not saved");
            helper.assertTrue(copy.items().getStackInSlot(FUEL).getCount() == 4, "Fuel was not saved");
            helper.succeed();
        });
    }

    @GameTest(template = "empty")
    public static void slotsOnlyTakeWhatBelongs(GameTestHelper helper) {
        IItemHandler items = place(helper).items();
        helper.assertTrue(items.isItemValid(FUEL, new ItemStack(Items.CHARCOAL)), "Should take charcoal");
        helper.assertTrue(items.isItemValid(FUEL, new ItemStack(Items.COAL_BLOCK)), "Should take coal blocks");
        helper.assertTrue(!items.isItemValid(FUEL, new ItemStack(Items.OAK_PLANKS)), "Should not take planks");
        helper.assertTrue(items.isItemValid(CHARGE, ModItems.RING_GADGET.toStack()), "Should take tools");
        helper.assertTrue(!items.isItemValid(CHARGE, new ItemStack(Items.COAL)), "Should not charge coal");
        helper.succeed();
    }

    /** What pipes and cables of other mods see. */
    @GameTest(template = "empty")
    public static void pipesCanAddFuelAndCablesCanTakePower(GameTestHelper helper) {
        CoalGeneratorBlockEntity generator = place(helper);
        BlockPos pos = generator.getBlockPos();
        IItemHandler pipe = helper.getLevel().getCapability(Capabilities.ItemHandler.BLOCK, pos, Direction.UP);
        helper.assertTrue(pipe.getSlots() == 1 && pipe.insertItem(0, new ItemStack(Items.COAL, 3), false).isEmpty(), "Fuel not accepted");
        helper.assertTrue(pipe.extractItem(0, 1, false).isEmpty(), "Pipes must not take fuel out");

        IEnergyStorage cable = helper.getLevel().getCapability(Capabilities.EnergyStorage.BLOCK, pos, Direction.UP);
        helper.runAfterDelay(5, () -> {
            helper.assertTrue(cable.extractEnergy(100, false) == 100, "No power to take");
            helper.assertTrue(cable.receiveEnergy(100, false) == 0, "Should not accept power");
            helper.succeed();
        });
    }

    @GameTest(template = "empty")
    public static void breakingItDropsTheContents(GameTestHelper helper) {
        CoalGeneratorBlockEntity generator = place(helper);
        generator.items().insertItem(CHARGE, ModItems.TEXTURISER_GADGET.toStack(), false);
        helper.setBlock(POS, Blocks.AIR);
        helper.assertItemEntityPresent(ModItems.TEXTURISER_GADGET.get(), POS, 2);
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void dropsItselfWhenMined(GameTestHelper helper) {
        CoalGeneratorBlockEntity generator = place(helper);
        var drops = Block.getDrops(generator.getBlockState(), helper.getLevel(), generator.getBlockPos(), generator);
        helper.assertTrue(drops.size() == 1 && drops.getFirst().is(ModItems.COAL_GENERATOR.get()), "Dropped " + drops);
        helper.assertTrue(new ItemStack(Items.WOODEN_PICKAXE).isCorrectToolForDrops(generator.getBlockState()), "Pickaxes should mine it");
        helper.succeed();
    }

    @GameTest(template = "empty")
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
        helper.assertTrue(generator.items().getStackInSlot(FUEL).getCount() == 10, "Coal not moved");
        helper.assertTrue(generator.items().getStackInSlot(CHARGE).is(ModItems.RING_GADGET.get()), "Tool not moved");
        helper.assertTrue(player.getInventory().getItem(2).getCount() == 10, "Dirt should stay");
        helper.succeed();
    }

    private static CoalGeneratorBlockEntity place(GameTestHelper helper) {
        helper.setBlock(POS, ModBlocks.COAL_GENERATOR.get());
        return helper.getBlockEntity(POS);
    }
}
