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
import com.joshuaberry.palettegadgets.registry.ModDataComponents;

import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

/**
 * Decides which block goes where before a big build starts, so it can be refused if there aren't enough. Choosing while
 * building isn't good enough for that: with a locked pattern, a random mix could need one stone more than expected.
 *
 * <p>Empty in creative mode, and when mixing whatever is in the hotbar, because then any block will do.
 *
 * @param blocks the chosen block for each position
 * @param exact  whether the choices would be the same every time, so they can be shown to the player beforehand
 */
public record BlockPlan(Map<BlockPos, ResourceLocation> blocks, boolean exact) {
    /** How many of a block are needed, and how many the player has. */
    public record Need(ResourceLocation block, int needed, int held) {}

    /** Chooses every block while building. */
    static final BlockPlan NONE = new BlockPlan(Map.of(), false);

    static BlockPlan make(Player player, ItemStack tool, List<BlockPos> targets, RandomSource random) {
        ResourceLocation selected = tool.get(ModDataComponents.SELECTED_BLOCK);
        LockedPalette locked = tool.get(ModDataComponents.LOCKED_PALETTE);
        boolean mixing = GadgetSettings.of(tool).random();
        // With too few in total there is no point in working it out, which could be slow for a huge shape.
        if (player.hasInfiniteMaterials() || (mixing ? locked == null : selected == null) || held(player, tool) < targets.size()) {
            return NONE;
        }
        Map<BlockPos, ResourceLocation> blocks = new HashMap<>();
        for (BlockPos pos : targets) {
            if (mixing) {
                PaletteGadgetItem.pickRandom(locked.entries(), ResourceLocation::toString, random, tool, pos)
                        .ifPresent(block -> blocks.put(pos, block));
            } else {
                blocks.put(pos, selected);
            }
        }
        return new BlockPlan(blocks, false);
    }

    /** Explains why the player can't finish this, or returns empty if they can. */
    Optional<Component> findShortage(Player player, ItemStack tool, List<BlockPos> targets) {
        if (player.hasInfiniteMaterials()) {
            return Optional.empty();
        }
        if (!exact && blocks.isEmpty()) { // not chosen beforehand, so only the total can be checked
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
        blocks.values().forEach(block -> needed.merge(block, 1, Integer::sum));
        return needed.entrySet().stream()
                .map(entry -> new Need(entry.getKey(), entry.getValue(), count(player, entry.getKey())))
                // By name when equal, so the list doesn't jump around.
                .sorted(Comparator.comparingInt(Need::needed).reversed().thenComparing(need -> need.block().toString()))
                .toList();
    }

    /** How many blocks the tool could use in total. */
    private static int held(Player player, ItemStack tool) {
        if (!GadgetSettings.of(tool).random()) {
            ResourceLocation selected = tool.get(ModDataComponents.SELECTED_BLOCK);
            return selected == null ? 0 : count(player, selected);
        }
        LockedPalette locked = tool.get(ModDataComponents.LOCKED_PALETTE);
        return locked == null
                ? HotbarPalette.read(player.getInventory()).stream().mapToInt(WeightedEntry::weight).sum()
                : locked.entries().stream().mapToInt(entry -> count(player, entry.value())).sum();
    }

    private static int count(Player player, ResourceLocation block) {
        return player.getInventory().items.stream()
                .filter(stack -> !stack.isEmpty() && LockedPalette.idOf(stack).equals(block))
                .mapToInt(ItemStack::getCount).sum();
    }
}
