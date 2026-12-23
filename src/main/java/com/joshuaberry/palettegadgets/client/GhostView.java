package com.joshuaberry.palettegadgets.client;

import java.util.Map;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.ColorResolver;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.lighting.LevelLightEngine;
import net.minecraft.world.level.material.FluidState;
import net.neoforged.neoforge.client.model.data.ModelData;

/**
 * The world as it would be with the preview's blocks in it. Block models look at their neighbours to leave out hidden sides, and
 * for shadows and connected textures, so without this every ghost would be drawn as if it stood alone.
 */
record GhostView(Level level, Map<BlockPos, BlockState> ghosts) implements BlockAndTintGetter {
    @Override
    public BlockState getBlockState(BlockPos pos) {
        BlockState ghost = ghosts.get(pos);
        return ghost != null ? ghost : level.getBlockState(pos);
    }

    @Override
    public FluidState getFluidState(BlockPos pos) {
        return getBlockState(pos).getFluidState();
    }

    @Override
    public BlockEntity getBlockEntity(BlockPos pos) {
        return ghosts.containsKey(pos) ? null : level.getBlockEntity(pos);
    }

    /** NeoForge: extra information some modded blocks' models need. */
    @Override
    public ModelData getModelData(BlockPos pos) {
        return ghosts.containsKey(pos) ? ModelData.EMPTY : level.getModelData(pos);
    }

    @Override
    public float getShade(Direction direction, boolean shade) {
        return level.getShade(direction, shade);
    }

    @Override
    public LevelLightEngine getLightEngine() {
        return level.getLightEngine();
    }

    @Override
    public int getBlockTint(BlockPos pos, ColorResolver colors) {
        return level.getBlockTint(pos, colors);
    }

    @Override
    public int getHeight() {
        return level.getHeight();
    }

    @Override
    public int getMinBuildHeight() {
        return level.getMinBuildHeight();
    }
}
