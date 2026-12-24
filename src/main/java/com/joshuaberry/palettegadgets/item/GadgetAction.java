package com.joshuaberry.palettegadgets.item;

import java.util.List;
import java.util.Optional;

import com.joshuaberry.palettegadgets.Config;
import com.joshuaberry.palettegadgets.network.SwapEffectPayload;
import com.joshuaberry.palettegadgets.placement.BlockExchanger;
import com.joshuaberry.palettegadgets.placement.BlockPlacer;
import com.joshuaberry.palettegadgets.undo.Change;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;

/** What a tool does at each position. The Texturiser Gadget only exchanges, the others can do both. */
public enum GadgetAction {
    /** Places new blocks where there is room. */
    BUILD {
        @Override
        public int energyPerBlock() {
            return Config.buildCost();
        }

        @Override
        int ticksFor(int blocks) {
            if (blocks == 1) {
                return 1;
            }
            // The square root follows the width of a square rather than its number of blocks, so the ripple spreads equally
            // fast in small and big ones.
            return Math.clamp(Math.round(Config.buildTicksPerWidth() * Math.sqrt(blocks)), 1, Config.maxBuildTicks());
        }

        @Override
        Optional<Change> apply(ServerLevel level, Player player, InteractionHand hand, ItemStack block, BlockHitResult hit, BlockPos target) {
            return BlockPlacer.place(level, player, hand, block, hit, target);
        }

        @Override
        Optional<Change> applyState(ServerLevel level, Player player, BlockState state, Direction side, BlockPos target) {
            return BlockPlacer.placeState(level, player, state, side, target);
        }

        @Override
        Optional<BlockState> stateAfter(Level level, Player player, InteractionHand hand, ItemStack block, BlockHitResult hit, BlockPos target) {
            return BlockPlacer.stateAfter(level, player, hand, block, hit, target);
        }

        @Override
        void onChanged(ServerLevel level, Player player, Item tool, List<Change> changes) {
            SwapEffectPayload.send(level, true, changes.stream()
                    .map(change -> new SwapEffectPayload.Swap(change.pos(), change.side(), change.after())).toList());
            BlockPos first = changes.getFirst().pos();
            // Vanilla doesn't send the placement sound to the player who placed the block, since their client normally
            // plays it. Ours doesn't place anything, so send it. Once is enough: 25 at the same time would be loud.
            SoundType sound = level.getBlockState(first).getSoundType(level, first, player);
            player.playNotifySound(sound.getPlaceSound(), SoundSource.BLOCKS, (sound.getVolume() + 1) / 2, sound.getPitch() * 0.8F);
        }
    },
    /** Swaps existing blocks for others. */
    EXCHANGE {
        /** Half a second. Stops a held button from swapping the same spot over and over, wasting blocks in survival. */
        private static final int COOLDOWN_TICKS = 10;

        @Override
        public int energyPerBlock() {
            return Config.exchangeCost();
        }

        @Override
        int ticksFor(int blocks) {
            int blocksPerTick = Math.ceilDiv(blocks, Config.exchangeTicks());
            return Math.ceilDiv(blocks, blocksPerTick);
        }

        @Override
        Optional<Change> apply(ServerLevel level, Player player, InteractionHand hand, ItemStack block, BlockHitResult hit, BlockPos target) {
            return BlockExchanger.exchange(level, player, hand, block, hit, target);
        }

        @Override
        Optional<Change> applyState(ServerLevel level, Player player, BlockState state, Direction side, BlockPos target) {
            return BlockExchanger.exchangeState(level, player, state, side, target);
        }

        @Override
        Optional<BlockState> stateAfter(Level level, Player player, InteractionHand hand, ItemStack block, BlockHitResult hit, BlockPos target) {
            return BlockExchanger.stateAfter(level, player, hand, block, hit, target);
        }

        @Override
        void onChanged(ServerLevel level, Player player, Item tool, List<Change> changes) {
            SwapEffectPayload.send(level, false, changes.stream()
                    .map(change -> new SwapEffectPayload.Swap(change.pos(), change.side(), change.before())).toList());
            BlockPos first = changes.getFirst().pos();
            SoundType sound = level.getBlockState(first).getSoundType(level, first, player);
            level.playSound(null, first, sound.getPlaceSound(), SoundSource.BLOCKS, (sound.getVolume() + 1) / 2, sound.getPitch() * 0.8F);
            player.getCooldowns().addCooldown(tool, COOLDOWN_TICKS);
        }
    };

    /** The FE used per block. */
    public abstract int energyPerBlock();

    /** How many ticks to spread a click over, given how many blocks it changes. 1 does everything at once. */
    abstract int ticksFor(int blocks);

    /** Uses one block on one target. Returns what changed, or empty if it didn't work. */
    abstract Optional<Change> apply(ServerLevel level, Player player, InteractionHand hand, ItemStack block, BlockHitResult hit, BlockPos target);

    /** Puts this exact block on one target. Doesn't take the item for it, which is up to the caller. */
    abstract Optional<Change> applyState(ServerLevel level, Player player, BlockState state, Direction side, BlockPos target);

    /** What {@link #apply} would put there, without doing it, or empty if it wouldn't work. Also works on the client. */
    abstract Optional<BlockState> stateAfter(Level level, Player player, InteractionHand hand, ItemStack block, BlockHitResult hit, BlockPos target);

    /** Called after each step of a click that changed something. */
    abstract void onChanged(ServerLevel level, Player player, Item tool, List<Change> changes);
}
