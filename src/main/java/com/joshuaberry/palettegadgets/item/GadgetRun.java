package com.joshuaberry.palettegadgets.item;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Queue;
import java.util.UUID;

import com.joshuaberry.palettegadgets.energy.GadgetEnergy;
import com.joshuaberry.palettegadgets.generator.GeneratorSwitch;
import com.joshuaberry.palettegadgets.palette.LockedPalette;
import com.joshuaberry.palettegadgets.placement.CopiedBlocks;
import com.joshuaberry.palettegadgets.placement.FoundBlock;
import com.joshuaberry.palettegadgets.undo.Change;
import com.joshuaberry.palettegadgets.undo.UndoHistory;

import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;

/**
 * The work of one click. It can be spread over several ticks, so big exchanges ripple outward instead of happening all
 * at once. Each step checks power, blocks and the held tool again, because anything can change in between. Server only.
 */
public final class GadgetRun {
    /** Clicks that are still being worked on, at most one per player. */
    private static final Map<UUID, GadgetRun> ACTIVE = new HashMap<>();

    /** A position to change, and the block that was there when the player clicked. */
    private record Target(BlockPos pos, Block block) {}

    private final ServerLevel level;
    private final Player player;
    private final InteractionHand hand;
    private final PaletteGadgetItem item;
    private final GadgetAction action;
    private final BlockPlan plan;
    private final BlockHitResult hit;
    private final Queue<Target> targets = new ArrayDeque<>();
    private final int totalBlocks;
    private final int totalTicks;
    private int ticksDone;
    private UndoHistory.Click undo;

    private GadgetRun(ServerLevel level, Player player, InteractionHand hand, PaletteGadgetItem item, BlockHitResult hit, List<BlockPos> positions, BlockPlan plan) {
        this.level = level;
        this.player = player;
        this.hand = hand;
        this.item = item;
        // Remembered, because the player could change the settings while this is going on.
        this.action = item.action(player.getItemInHand(hand));
        this.plan = plan;
        this.hit = hit;
        for (BlockPos pos : positions) {
            targets.add(new Target(pos, level.getBlockState(pos).getBlock()));
        }
        this.totalBlocks = positions.size();
        this.totalTicks = Math.max(1, item.ticksFor(player.getItemInHand(hand), positions.size()));
    }

    /** Does the first step straight away and the rest over the next ticks. Returns whether the first step did anything. */
    static boolean start(ServerLevel level, Player player, InteractionHand hand, PaletteGadgetItem item, BlockHitResult hit, List<BlockPos> positions, BlockPlan plan) {
        GadgetRun run = new GadgetRun(level, player, hand, item, hit, positions, plan);
        ACTIVE.put(player.getUUID(), run);
        if (run.step()) {
            ACTIVE.remove(player.getUUID());
        }
        return run.undo != null || ACTIVE.containsKey(player.getUUID());
    }

    static boolean isBusy(Player player) {
        return ACTIVE.containsKey(player.getUUID());
    }

    /** Leaves the rest of the player's current click undone. */
    public static void stop(Player player) {
        GadgetRun run = ACTIVE.remove(player.getUUID());
        if (run != null) {
            run.reroll();
        }
    }

    /** Does the rest of the player's current click immediately. */
    public static void finish(Player player) {
        GadgetRun run = ACTIVE.remove(player.getUUID());
        while (run != null && !run.step()) {}
    }

    /** Called once per server tick. */
    public static void tickAll() {
        ACTIVE.values().removeIf(GadgetRun::step);
    }

    public static void stopAll() {
        ACTIVE.clear();
    }

    /** Works on the next few positions. Returns true when finished or unable to go on. */
    private boolean step() {
        boolean finished = changeNext();
        if (finished) {
            reroll(); // only now, so that the preview keeps showing the right blocks for the part that is still to come
        }
        return finished;
    }

    private void reroll() {
        ItemStack tool = player.getItemInHand(hand);
        if (tool.is(item)) {
            PaletteGadgetItem.reroll(tool, level.getRandom());
        }
    }

    private boolean changeNext() {
        ItemStack tool = player.getItemInHand(hand);
        if (player.isRemoved() || !player.isAlive() || player.level() != level || !tool.is(item)) {
            return true; // left, died, changed dimension or put the tool away
        }

        // How many should be left after this tick. Counting from the total, instead of a fixed number per tick, allows
        // speeds in between, such as 5 blocks every 4 ticks.
        ticksDone++;
        int left = totalBlocks - (int) Math.ceilDiv((long) totalBlocks * ticksDone, totalTicks);
        List<Change> changes = new ArrayList<>();
        boolean stopped = false;
        while (targets.size() > left && !targets.isEmpty() && !stopped) {
            Target target = targets.remove();
            // Someone may have changed the block since the click.
            if (level.getBlockState(target.pos()).is(target.block())) {
                stopped = !change(tool, target.pos(), changes);
            }
        }

        if (!changes.isEmpty()) {
            if (undo == null) {
                undo = UndoHistory.begin(player, level);
            }
            changes.forEach(undo::add);
            action.onChanged(level, player, item, changes);
        }
        return stopped || targets.isEmpty();
    }

    /** Tries to change one position. Returns false if the tool can't go on at all. */
    private boolean change(ItemStack tool, BlockPos pos, List<Change> changes) {
        int cost = player.hasInfiniteMaterials() ? 0 : action.energyPerBlock();
        if (GadgetEnergy.get(tool) < cost) {
            player.displayClientMessage(Component.translatable(GeneratorSwitch.isEnabled()
                    ? "message.palettegadgets.no_power"
                    : "message.palettegadgets.no_power.other_mods"), true);
            return false;
        }
        ResourceLocation planned = plan.blocks().get(pos);
        BlockState exact = plan.states().get(pos);
        if (exact != null) {
            return copy(tool, pos, exact, planned, cost, changes);
        }
        // Look for the block again each time, because the previous one may have used up a stack.
        Optional<FoundBlock> picked;
        if (planned != null && plan.anywhere()) {
            picked = FoundBlock.anywhere(player, planned);
        } else {
            // Nothing is planned if the blocks should have run out by now, and a planned one can be gone if the player has moved it.
            // Go on with whatever is left.
            picked = Optional.ofNullable(planned).flatMap(block -> PaletteGadgetItem.findPlanned(player, tool, block))
                    .or(() -> PaletteGadgetItem.pickBlock(player, tool, pos));
        }
        if (picked.isEmpty()) {
            if (planned == null || !plan.anywhere()) {
                PaletteGadgetItem.explainNoBlock(player, tool);
            } else { // there were enough at the start, but the player has used or dropped some since
                player.displayClientMessage(Component.translatable("message.palettegadgets.out_of", LockedPalette.nameOf(planned)), true);
            }
            return false;
        }
        FoundBlock block = picked.get();
        action.apply(level, player, hand, block.stack(), hit, pos).ifPresent(change -> {
            changes.add(block.storage() == null ? change : change.fromStorage());
            if (cost > 0) {
                GadgetEnergy.set(tool, GadgetEnergy.get(tool) - cost);
            }
        });
        block.putBack(player);
        return true;
    }

    /** The same, for a block that has to be placed exactly like this. */
    private boolean copy(ItemStack tool, BlockPos pos, BlockState state, ResourceLocation block, int cost, List<Change> changes) {
        boolean free = player.hasInfiniteMaterials();
        int amount = CopiedBlocks.cost(state);
        if (!free && FoundBlock.count(player, block) < amount) {
            player.displayClientMessage(Component.translatable("message.palettegadgets.out_of", LockedPalette.nameOf(block)), true);
            return false;
        }
        action.applyState(level, player, state, hit.getDirection(), pos).ifPresent(change -> {
            if (!free) {
                FoundBlock.Payment paid = FoundBlock.take(player, block, amount);
                change = change.paidWith(paid.items(), paid.fromStorage());
                GadgetEnergy.set(tool, GadgetEnergy.get(tool) - cost);
            }
            changes.add(change);
        });
        return true;
    }
}
