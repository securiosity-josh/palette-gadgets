package com.joshuaberry.palettegadgets.generator;

import com.joshuaberry.palettegadgets.Config;
import com.joshuaberry.palettegadgets.registry.ModBlocks;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.Containers;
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
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.energy.EnergyStorage;
import net.neoforged.neoforge.energy.IEnergyStorage;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.items.wrapper.RangedWrapper;

/** Holds the generator's fuel, power and progress, and does its work each tick. */
public class CoalGeneratorBlockEntity extends BlockEntity implements MenuProvider {
    public static final int CAPACITY = 100_000;
    /** Most FE per tick into the charging slot, and into each neighbouring block. */
    private static final int MAX_OUTPUT = 1_000;

    private final GeneratorItems items = new GeneratorItems() {
        @Override
        protected void onContentsChanged(int slot) {
            setChanged(); // tells Minecraft to save this block entity
        }
    };

    /** For hoppers and pipes: they can add fuel, but not take it back out or touch the charging slot. */
    private final IItemHandler fuelInput = new RangedWrapper(items, GeneratorItems.FUEL, GeneratorItems.FUEL + 1) {
        @Override
        public ItemStack extractItem(int slot, int amount, boolean simulate) {
            return ItemStack.EMPTY;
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
                case CoalGeneratorMenu.ENERGY_LOW -> energy.getEnergyStored() & 0xFFFF;
                case CoalGeneratorMenu.ENERGY_HIGH -> energy.getEnergyStored() >>> 16;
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
        if (CAPACITY - energy.getEnergyStored() < Math.min(output, CAPACITY)) {
            return; // full: pause the fire rather than waste fuel
        }
        if (burnTicksLeft == 0) {
            ItemStack fuel = items.getStackInSlot(GeneratorItems.FUEL);
            if (fuel.isEmpty()) {
                return;
            }
            burnTicksTotal = burnTicksLeft = GeneratorItems.burnTicks(fuel);
            items.extractItem(GeneratorItems.FUEL, 1, false);
        }
        if (burnTicksLeft > 0) {
            burnTicksLeft--;
            energy.change(output);
        }
    }

    private void chargeItem() {
        IEnergyStorage target = items.getStackInSlot(GeneratorItems.CHARGE).getCapability(Capabilities.EnergyStorage.ITEM);
        if (target != null) {
            sendTo(target);
        }
    }

    private void powerNeighbours(Level level, BlockPos pos) {
        if (energy.getEnergyStored() == 0) {
            return;
        }
        for (Direction side : Direction.values()) {
            IEnergyStorage target = level.getCapability(Capabilities.EnergyStorage.BLOCK, pos.relative(side), side.getOpposite());
            if (target != null) {
                sendTo(target);
            }
        }
    }

    private void sendTo(IEnergyStorage target) {
        int sent = target.receiveEnergy(Math.min(MAX_OUTPUT, energy.getEnergyStored()), false);
        if (sent > 0) {
            energy.change(-sent);
        }
    }

    void dropContents() {
        for (int slot = 0; slot < items.getSlots(); slot++) {
            Containers.dropItemStack(level, worldPosition.getX(), worldPosition.getY(), worldPosition.getZ(), items.getStackInSlot(slot));
        }
    }

    public IItemHandler fuelInput() {
        return fuelInput;
    }

    /** All slots, for the menu and tests. */
    public IItemHandler items() {
        return items;
    }

    public IEnergyStorage energy() {
        return energy;
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.put("items", items.serializeNBT(registries));
        tag.put("energy", energy.serializeNBT(registries));
        tag.putInt("burn_left", burnTicksLeft);
        tag.putInt("burn_total", burnTicksTotal);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        items.deserializeNBT(registries, tag.getCompound("items"));
        if (tag.contains("energy")) {
            energy.deserializeNBT(registries, tag.get("energy"));
        }
        burnTicksLeft = tag.getInt("burn_left");
        burnTicksTotal = tag.getInt("burn_total");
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
    private class GeneratorEnergy extends EnergyStorage {
        GeneratorEnergy() {
            super(CAPACITY, 0, MAX_OUTPUT);
        }

        @Override
        public int extractEnergy(int amount, boolean simulate) {
            int extracted = super.extractEnergy(amount, simulate);
            if (extracted > 0 && !simulate) {
                setChanged();
            }
            return extracted;
        }

        void change(int amount) {
            energy = Math.clamp((long) energy + amount, 0, capacity);
            setChanged();
        }
    }
}
