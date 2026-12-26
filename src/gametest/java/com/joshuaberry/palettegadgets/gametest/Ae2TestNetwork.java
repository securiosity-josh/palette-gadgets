package com.joshuaberry.palettegadgets.gametest;

import appeng.api.config.Actionable;
import appeng.api.networking.IGrid;
import appeng.api.networking.security.IActionSource;
import appeng.api.stacks.AEItemKey;
import appeng.api.storage.MEStorage;
import appeng.blockentity.networking.WirelessAccessPointBlockEntity;
import appeng.blockentity.storage.DriveBlockEntity;
import appeng.core.definitions.AEBlocks;
import appeng.core.definitions.AEItems;
import appeng.menu.SlotSemantics;
import appeng.menu.implementations.WirelessAccessPointMenu;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;

/** A small ME network near the ceiling of a test: power, a drive with one cell, and an access point. Only loaded if AE2 is installed. */
final class Ae2TestNetwork {
    private static final BlockPos POWER = new BlockPos(1, 5, 1);
    private static final BlockPos DRIVE = POWER.east();
    private static final BlockPos ACCESS_POINT = POWER.above();

    private final GameTestHelper helper;

    Ae2TestNetwork(GameTestHelper helper) {
        this.helper = helper;
        helper.setBlock(POWER, AEBlocks.CREATIVE_ENERGY_CELL.block());
        helper.setBlock(DRIVE, AEBlocks.DRIVE.block());
        // It only connects at its back.
        helper.setBlock(ACCESS_POINT, AEBlocks.WIRELESS_ACCESS_POINT.block().defaultBlockState()
                .setValue(BlockStateProperties.FACING, Direction.UP));
        helper.getBlockEntity(DRIVE, DriveBlockEntity.class).getInternalInventory().addItems(AEItems.ITEM_CELL_64K.stack());
    }

    private WirelessAccessPointBlockEntity accessPoint() {
        return helper.getBlockEntity(ACCESS_POINT, WirelessAccessPointBlockEntity.class);
    }

    /** It takes a few ticks to start. */
    void assertReady() {
        helper.assertTrue(accessPoint().isActive(), "The access point isn't active");
        IGrid grid = accessPoint().getGrid();
        helper.assertTrue(grid != null && !grid.getMachines(DriveBlockEntity.class).isEmpty(), "The drive isn't connected");
        ItemStack test = new ItemStack(Items.BEDROCK);
        helper.assertTrue(storage().insert(AEItemKey.of(test), 1, Actionable.SIMULATE, IActionSource.empty()) == 1, "The drive isn't ready");
    }

    private MEStorage storage() {
        return accessPoint().getGrid().getStorageService().getInventory();
    }

    void add(ItemStack stack) {
        long added = storage().insert(AEItemKey.of(stack), stack.getCount(), Actionable.MODULATE, IActionSource.empty());
        helper.assertTrue(added == stack.getCount(), "Only " + added + " fit in the network");
    }

    int count(ItemStack stack) {
        return (int) storage().extract(AEItemKey.of(stack), Integer.MAX_VALUE, Actionable.SIMULATE, IActionSource.empty());
    }

    /** Puts an item in the slot of the access point's screen, as a player would, and returns what comes out. */
    ItemStack linkInScreen(Player player, ItemStack stack) {
        WirelessAccessPointMenu menu = new WirelessAccessPointMenu(0, player.getInventory(), accessPoint());
        Slot in = menu.getSlots(SlotSemantics.MACHINE_INPUT).getFirst();
        helper.assertTrue(in.mayPlace(stack), "The access point doesn't accept " + stack);
        in.set(stack);
        return menu.getSlots(SlotSemantics.MACHINE_OUTPUT).getFirst().getItem().copy();
    }

    void cutPower() {
        helper.setBlock(POWER, Blocks.AIR);
    }

    void removeAccessPoint() {
        helper.setBlock(ACCESS_POINT, Blocks.AIR);
    }
}
