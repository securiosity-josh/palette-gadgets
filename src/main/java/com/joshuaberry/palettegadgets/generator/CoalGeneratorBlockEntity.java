package com.joshuaberry.palettegadgets.generator;

import com.joshuaberry.palettegadgets.Config;
import com.joshuaberry.palettegadgets.registry.ModBlocks;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.world.Containers;
import net.minecraft.world.ItemStackWithSlot;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.transfer.DelegatingResourceHandler;
import net.neoforged.neoforge.transfer.RangedResourceHandler;
import net.neoforged.neoforge.transfer.ResourceHandler;
import net.neoforged.neoforge.transfer.access.ItemAccess;
import net.neoforged.neoforge.transfer.energy.EnergyHandler;
import net.neoforged.neoforge.transfer.energy.EnergyHandlerUtil;
import net.neoforged.neoforge.transfer.energy.SimpleEnergyHandler;
import net.neoforged.neoforge.transfer.item.ItemResource;
import net.neoforged.neoforge.transfer.transaction.TransactionContext;

/** Holds the generator's fuel, power and progress, and does its work each tick. */
public class CoalGeneratorBlockEntity extends BlockEntity implements MenuProvider {
    public static final int CAPACITY = 100_000;
    /** Most FE per tick into the charging slot, and into each neighbouring block. */
    private static final int MAX_OUTPUT = 1_000;

    private final GeneratorItems items = new GeneratorItems(() -> getLevel().fuelValues()) {
        @Override
        protected void onContentsChanged(int slot, ItemStack before) {
            setChanged(); // tells Minecraft to save this block entity
        }
    };

    /** For hoppers and pipes: they can add fuel, but not take it back out or touch the charging slot. */
    private final ResourceHandler<ItemResource> fuelInput = new DelegatingResourceHandler<>(
            RangedResourceHandler.ofSingleIndex(items, GeneratorItems.FUEL)) {
        @Override
        public int extract(int slot, ItemResource item, int amount, TransactionContext transaction) {
            return 0;
        }

        @Override
        public int extract(ItemResource item, int amount, TransactionContext transaction) {
            return 0;
        }
    };

    private final GeneratorEnergy energy = new GeneratorEnergy();
    private int burnTicksLeft;
    private int burnTicksTotal;

    /** The numbers shown in the menu, which Minecraft keeps in sync while it is open. */
    private final ContainerData menuData = new ContainerData() {
        @Override
        public int get(int index) {
            return switch (index) {
                case CoalGeneratorMenu.BURN_LEFT -> burnTicksLeft;
                case CoalGeneratorMenu.BURN_TOTAL -> burnTicksTotal;
                // Each number is sent as 16 bits, too few for the stored FE, so send it in two halves.
                case CoalGeneratorMenu.ENERGY_LOW -> energy.getAmountAsInt() & 0xFFFF;
                case CoalGeneratorMenu.ENERGY_HIGH -> energy.getAmountAsInt() >>> 16;
                default -> 0;
            };
        }

        @Override
        public void set(int index, int value) {} // only used on the client, which has its own copy

        @Override
        public int getCount() {
            return CoalGeneratorMenu.DATA_COUNT;
        }
    };

    public CoalGeneratorBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlocks.COAL_GENERATOR_ENTITY.get(), pos, state);
    }

    static void serverTick(Level level, BlockPos pos, BlockState state, CoalGeneratorBlockEntity generator) {
        generator.burn();
        generator.chargeItem();
        generator.powerNeighbours(level, pos);

        boolean lit = generator.burnTicksLeft > 0;
        if (state.getValue(CoalGeneratorBlock.LIT) != lit) {
            level.setBlock(pos, state.setValue(CoalGeneratorBlock.LIT, lit), Block.UPDATE_ALL);
        }
    }

    private void burn() {
        int output = Config.generatorOutput();
        if (CAPACITY - energy.getAmountAsInt() < Math.min(output, CAPACITY)) {
            return; // full: pause the fire rather than waste fuel
        }
        if (burnTicksLeft == 0) {
            ItemResource fuel = items.getResource(GeneratorItems.FUEL);
            if (fuel.isEmpty()) {
                return;
            }
            burnTicksTotal = burnTicksLeft = items.burnTicks(fuel);
            items.set(GeneratorItems.FUEL, fuel, items.getAmountAsInt(GeneratorItems.FUEL) - 1);
        }
        if (burnTicksLeft > 0) {
            burnTicksLeft--;
            energy.change(output);
        }
    }

    private void chargeItem() {
        // The access lets the item in the slot be replaced by one with more power.
        EnergyHandler target = ItemAccess.forHandlerIndex(items, GeneratorItems.CHARGE).getCapability(Capabilities.Energy.ITEM);
        if (target != null) {
            sendTo(target);
        }
    }

    private void powerNeighbours(Level level, BlockPos pos) {
        if (energy.getAmountAsInt() == 0) {
            return;
        }
        for (Direction side : Direction.values()) {
            EnergyHandler target = level.getCapability(Capabilities.Energy.BLOCK, pos.relative(side), side.getOpposite());
            if (target != null) {
                sendTo(target);
            }
        }
    }

    private void sendTo(EnergyHandler target) {
        EnergyHandlerUtil.move(energy, target, MAX_OUTPUT, null);
    }

    /** Called when the block is removed, but not when only its state changes, such as lighting up. */
    @Override
    public void preRemoveSideEffects(BlockPos pos, BlockState state) {
        super.preRemoveSideEffects(pos, state);
        items.copyToList().forEach(stack -> Containers.dropItemStack(level, pos.getX(), pos.getY(), pos.getZ(), stack));
    }

    public ResourceHandler<ItemResource> fuelInput() {
        return fuelInput;
    }

    /** All slots, for the menu and tests. */
    public ResourceHandler<ItemResource> items() {
        return items;
    }

    public EnergyHandler energy() {
        return energy;
    }

    @Override
    protected void saveAdditional(ValueOutput output) {
        super.saveAdditional(output);
        items.serialize(output.child("items"));
        output.putInt("energy", energy.getAmountAsInt());
        output.putInt("burn_left", burnTicksLeft);
        output.putInt("burn_total", burnTicksTotal);
    }

    @Override
    protected void loadAdditional(ValueInput input) {
        super.loadAdditional(input);
        ValueInput savedItems = input.childOrEmpty("items");
        items.deserialize(savedItems);
        // Worlds from Minecraft 1.21.1 have the items in a different format.
        for (ItemStackWithSlot old : savedItems.listOrEmpty("Items", ItemStackWithSlot.CODEC)) {
            if (old.isValidInContainer(items.size())) {
                items.set(old.slot(), ItemResource.of(old.stack()), old.stack().getCount());
            }
        }
        energy.set(Math.clamp(input.getIntOr("energy", 0), 0, CAPACITY));
        burnTicksLeft = input.getIntOr("burn_left", 0);
        burnTicksTotal = input.getIntOr("burn_total", 0);
    }

    @Override
    public Component getDisplayName() {
        return getBlockState().getBlock().getName();
    }

    @Override
    public AbstractContainerMenu createMenu(int id, Inventory inventory, Player player) {
        return new CoalGeneratorMenu(id, inventory, items, menuData, ContainerLevelAccess.create(level, worldPosition));
    }

    /** Other blocks can take power out, but not put it in. */
    private class GeneratorEnergy extends SimpleEnergyHandler {
        GeneratorEnergy() {
            super(CAPACITY, 0, MAX_OUTPUT);
        }

        @Override
        protected void onEnergyChanged(int before) {
            setChanged();
        }

        void change(int amount) {
            set(Math.clamp((long) energy + amount, 0, capacity));
        }
    }
}
