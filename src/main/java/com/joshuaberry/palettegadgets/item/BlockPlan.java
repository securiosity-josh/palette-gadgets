package com.joshuaberry.palettegadgets.item;

import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import com.joshuaberry.palettegadgets.energy.GadgetEnergy;
import com.joshuaberry.palettegadgets.palette.HotbarPalette;
import com.joshuaberry.palettegadgets.palette.LockedPalette;
import com.joshuaberry.palettegadgets.palette.WeightedEntry;
import com.joshuaberry.palettegadgets.placement.CopiedBlocks;
import com.joshuaberry.palettegadgets.placement.FoundBlock;
import com.joshuaberry.palettegadgets.registry.ModDataComponents;

import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;

/**
 * The blocks a click is going to use, chosen before it starts. The client makes the same plan, to show it beforehand, so it
 * must only depend on things both sides know.
 *
 * @param blocks   the chosen block for each position. Positions may be missing, if the blocks or power run out before then
 * @param anywhere whether to keep to this plan and take the blocks from anywhere. If not, the tool goes on with what it has when a
 *                 planned block is gone
 * @param states   exactly how each block should be placed. Empty if that follows from the click, as when placing by hand
 */
public record BlockPlan(Map<BlockPos, ResourceLocation> blocks, boolean anywhere, Map<BlockPos, BlockState> states) {
    BlockPlan(Map<BlockPos, ResourceLocation> blocks, boolean anywhere) {
        this(blocks, anywhere, Map.of());
    }

    /** For copying blocks exactly as they are, whichever way the player is looking. */
    static BlockPlan copy(Map<BlockPos, BlockState> states) {
        Map<BlockPos, ResourceLocation> blocks = new HashMap<>();
        states.forEach((pos, state) -> blocks.put(pos, CopiedBlocks.itemId(state)));
        return new BlockPlan(blocks, true, states);
    }

    /** How many items the block at this position takes. Always 1, except for copies of things like double slabs. */
    private int amount(BlockPos pos) {
        BlockState state = states.get(pos);
        return state == null ? 1 : CopiedBlocks.cost(state);
    }

    /** How many of a block are needed, and how many the player has. */
    public record Need(ResourceLocation block, int needed, int held) {}

    /** Says whether using this block at this position would change anything. If not, it isn't used up. */
    interface Check {
        boolean wouldChange(BlockPos pos, ResourceLocation block);
    }

    /** Nothing chosen, because there is nothing to choose from or not enough of it. */
    static final BlockPlan NONE = new BlockPlan(Map.of(), false);

    /** For tools that only start if there is enough for every target. */
    static BlockPlan forAll(Player player, ItemStack tool, List<BlockPos> targets) {
        // With too few in total there is no point in working it out, which could be slow for a huge shape.
        if (!player.hasInfiniteMaterials() && held(player, tool) < targets.size()) {
            return NONE;
        }
        return new Planner(player, tool, false).plan(targets, Integer.MAX_VALUE, (pos, block) -> true);
    }

    /** For tools that go on until they run out of blocks or power. */
    static BlockPlan untilOut(Player player, ItemStack tool, List<BlockPos> targets, Check check) {
        int cost = player.hasInfiniteMaterials() ? 0 : ((PaletteGadgetItem) tool.getItem()).action(tool).energyPerBlock();
        return new Planner(player, tool, true).plan(targets, cost == 0 ? Integer.MAX_VALUE : GadgetEnergy.get(tool) / cost, check);
    }

    /** Goes through a click in order, keeping count of the blocks that would be left. Doesn't touch the inventory. */
    private static final class Planner {
        private final ItemStack tool;
        private final boolean random;
        /** Whether to stop when a block runs out. */
        private final boolean limited;
        /** Whether the odds follow the number of blocks left. */
        private final boolean followsStock;
        private final boolean anywhere;
        private List<WeightedEntry<ResourceLocation>> entries;
        private final Map<ResourceLocation, Integer> left = new HashMap<>();

        Planner(Player player, ItemStack tool, boolean stopWhenOut) {
            this.tool = tool;
            this.random = GadgetSettings.of(tool).random();
            boolean free = player.hasInfiniteMaterials();
            LockedPalette locked = tool.get(ModDataComponents.LOCKED_PALETTE);
            if (!random) {
                ResourceLocation selected = tool.get(ModDataComponents.SELECTED_BLOCK);
                entries = selected == null ? List.of() : List.of(new WeightedEntry<>(selected, 1));
            } else {
                entries = (locked == null ? LockedPalette.capture(player.getInventory()) : locked).entries();
            }
            boolean mixesHotbar = random && locked == null;
            this.anywhere = !random || locked != null && !stopWhenOut;
            this.limited = stopWhenOut && !free;
            this.followsStock = mixesHotbar && !free;
            for (WeightedEntry<ResourceLocation> entry : entries) {
                left.put(entry.value(), mixesHotbar ? entry.weight() : FoundBlock.count(player, entry.value()));
            }
            if (stopWhenOut && random && locked != null && locked.firstMissing(player).isPresent()) {
                entries = List.of(); // the tool won't start
            }
        }

        BlockPlan plan(List<BlockPos> targets, int affordable, Check check) {
            Map<BlockPos, ResourceLocation> blocks = new HashMap<>();
            for (BlockPos pos : targets) {
                // A locked pattern stops as soon as any of its blocks runs out.
                if (affordable == 0 || limited && !followsStock && entries.stream().anyMatch(entry -> left.get(entry.value()) == 0)) {
                    break;
                }
                Optional<ResourceLocation> picked = random
                        ? PaletteGadgetItem.pickRandom(entries, ResourceLocation::toString, tool, pos)
                        : entries.stream().map(WeightedEntry::value).findFirst();
                if (picked.isEmpty()) {
                    break;
                }
                blocks.put(pos, picked.get());
                if (check.wouldChange(pos, picked.get())) {
                    affordable--;
                    use(picked.get());
                }
            }
            return blocks.isEmpty() ? NONE : new BlockPlan(blocks, anywhere);
        }

        private void use(ResourceLocation block) {
            left.merge(block, -1, Integer::sum);
            if (followsStock) {
                entries = entries.stream().map(entry -> entry.value().equals(block)
                        ? new WeightedEntry<>(block, left.get(block)) : entry).toList();
            }
        }
    }

    /** Explains why the player can't finish this, or returns empty if they can. */
    Optional<Component> findShortage(Player player, ItemStack tool, List<BlockPos> targets) {
        if (player.hasInfiniteMaterials()) {
            return Optional.empty();
        }
        if (this == NONE) { // not chosen beforehand, so only the total can be checked
            if (!GadgetSettings.of(tool).random() && !tool.has(ModDataComponents.SELECTED_BLOCK)) {
                return Optional.of(((PaletteGadgetItem) tool.getItem()).pickHint());
            }
            int held = held(player, tool);
            if (held < targets.size()) {
                return Optional.of(Component.translatable("message.palettegadgets.needs_blocks", targets.size(), held));
            }
        }
        for (Need need : needs(player)) {
            if (need.held() < need.needed()) {
                return Optional.of(Component.translatable("message.palettegadgets.needs_block",
                        need.needed(), LockedPalette.nameOf(need.block()), need.held()));
            }
        }
        long energy = (long) targets.size() * ((PaletteGadgetItem) tool.getItem()).action(tool).energyPerBlock();
        return energy > GadgetEnergy.get(tool)
                ? Optional.of(Component.translatable("message.palettegadgets.needs_power", String.format("%,d", energy)))
                : Optional.empty();
    }

    /** What this takes, most used first. */
    public List<Need> needs(Player player) {
        Map<ResourceLocation, Integer> needed = new HashMap<>();
        blocks.forEach((pos, block) -> needed.merge(block, amount(pos), Integer::sum));
        return needed.entrySet().stream()
                .map(entry -> new Need(entry.getKey(), entry.getValue(), FoundBlock.count(player, entry.getKey())))
                // By name when equal, so the list doesn't jump around.
                .sorted(Comparator.comparingInt(Need::needed).reversed().thenComparing(need -> need.block().toString()))
                .toList();
    }

    /** How many blocks the tool could use in total. */
    private static int held(Player player, ItemStack tool) {
        if (!GadgetSettings.of(tool).random()) {
            ResourceLocation selected = tool.get(ModDataComponents.SELECTED_BLOCK);
            return selected == null ? 0 : FoundBlock.count(player, selected);
        }
        LockedPalette locked = tool.get(ModDataComponents.LOCKED_PALETTE);
        return locked == null
                ? HotbarPalette.read(player.getInventory()).stream().mapToInt(WeightedEntry::weight).sum()
                : locked.entries().stream().mapToInt(entry -> FoundBlock.count(player, entry.value())).sum();
    }
}
