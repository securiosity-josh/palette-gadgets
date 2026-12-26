package com.joshuaberry.palettegadgets.undo;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import com.joshuaberry.palettegadgets.item.GadgetRun;
import com.joshuaberry.palettegadgets.network.SwapEffectPayload;
import com.joshuaberry.palettegadgets.placement.BlockExchanger;
import com.joshuaberry.palettegadgets.placement.CarriedStorage;

import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.level.block.state.properties.Property;

/**
 * Remembers each player's recent clicks so they can be undone. Server only, and kept in memory: it is forgotten when
 * the player leaves or the server stops.
 *
 * <p>Undoing is an exact reverse: the player gets back the item they used and hands back what the old block gave them.
 * Anything looser would let players duplicate items by exchanging and undoing.
 */
public final class UndoHistory {
    private static final int MAX_CLICKS = 20;
    /** Undoing a huge ring changes thousands of blocks at once. Showing them all shrinking would only cause stutter. */
    private static final int MAX_ANIMATED = 1024;
    private static final Map<UUID, Deque<Click>> HISTORY = new HashMap<>();

    private UndoHistory() {}

    /** Everything changed by one click. An exchange adds to it over several ticks. */
    public static final class Click {
        private final ResourceKey<Level> dimension;
        private List<Change> changes = new ArrayList<>();

        private Click(ResourceKey<Level> dimension) {
            this.dimension = dimension;
        }

        public void add(Change change) {
            // If nothing really changed there is nothing to reverse, and refunding it would create items.
            if (change.before() != change.after()) {
                changes.add(change);
            }
        }
    }

    /** Starts recording a new click. */
    public static Click begin(Player player, Level level) {
        Deque<Click> clicks = HISTORY.computeIfAbsent(player.getUUID(), id -> new ArrayDeque<>());
        Click click = new Click(level.dimension());
        clicks.push(click);
        if (clicks.size() > MAX_CLICKS) {
            clicks.removeLast();
        }
        return click;
    }

    public static void forget(Player player) {
        HISTORY.remove(player.getUUID());
    }

    public static void clear() {
        HISTORY.clear();
    }

    /** Reverses the player's last click, as far as possible, and tells them how it went. */
    public static void undoLast(Player player) {
        GadgetRun.stop(player); // if a big exchange is still going, undo what it has done so far
        player.sendOverlayMessage(undo(player));
    }

    private static Component undo(Player player) {
        Deque<Click> clicks = HISTORY.getOrDefault(player.getUUID(), new ArrayDeque<>());
        while (!clicks.isEmpty() && clicks.peek().changes.isEmpty()) {
            clicks.pop();
        }
        if (clicks.isEmpty()) {
            return Component.translatable("message.palettegadgets.undo.nothing");
        }
        Click click = clicks.peek();
        if (!(player.level() instanceof ServerLevel level) || level.dimension() != click.dimension) {
            return Component.translatable("message.palettegadgets.undo.other_dimension");
        }

        List<Change> undone = new ArrayList<>();
        List<Change> waiting = new ArrayList<>(); // can't be undone yet, but may be on another try
        int impossible = 0;
        Component needed = null;
        for (Change change : click.changes.reversed()) {
            if (!level.isLoaded(change.pos())) {
                waiting.add(change);
            } else if (!isUntouched(level, change)) {
                impossible++;
            } else {
                ItemStack missing = player.hasInfiniteMaterials() ? ItemStack.EMPTY : firstMissing(player, change.gained());
                if (!missing.isEmpty()) {
                    waiting.add(change);
                    needed = missing.getHoverName();
                } else if (BlockExchanger.restore(level, player, change)) {
                    settle(player, change);
                    undone.add(change);
                } else {
                    impossible++; // protected by another mod
                }
            }
        }

        click.changes = new ArrayList<>(waiting.reversed());
        if (waiting.isEmpty()) {
            clicks.pop();
        }
        if (!undone.isEmpty()) {
            SwapEffectPayload.send(level, false, undone.stream()
                    .limit(MAX_ANIMATED)
                    .map(change -> new SwapEffectPayload.Swap(change.pos(), change.side(), change.after())).toList());
            Change first = undone.getFirst();
            SoundType sound = first.after().getSoundType(level, first.pos(), player);
            level.playSound(null, first.pos(), sound.getBreakSound(), SoundSource.BLOCKS, (sound.getVolume() + 1) / 2, sound.getPitch() * 0.8F);
        }

        if (needed != null) {
            return Component.translatable("message.palettegadgets.undo.needs_items", undone.size(), needed);
        }
        if (!waiting.isEmpty()) {
            return Component.translatable("message.palettegadgets.undo.too_far", undone.size());
        }
        return impossible > 0
                ? Component.translatable("message.palettegadgets.undo.some", undone.size(), impossible)
                : Component.translatable("message.palettegadgets.undo.done", undone.size());
    }

    /** Whether the block is still the one the tool put there. If not, undoing could destroy later work. */
    private static boolean isUntouched(ServerLevel level, Change change) {
        BlockState now = level.getBlockState(change.pos());
        // Blocks that store things, like a chest placed with a ring, may have been filled since.
        if (!now.is(change.after().getBlock()) || now.hasBlockEntity()) {
            return false;
        }
        // Directions and connections may change by themselves, as with fences. But a number or slab type usually means
        // an amount, such as a second slab or more candles, and undoing that would destroy the extra ones.
        for (Property<?> property : now.getProperties()) {
            boolean isAmount = property == BlockStateProperties.SLAB_TYPE
                    || property instanceof IntegerProperty && property != BlockStateProperties.DISTANCE;
            if (isAmount && !now.getValue(property).equals(change.after().getValue(property))) {
                return false;
            }
        }
        return true;
    }

    /** The first of these stacks the player doesn't have enough of, or an empty stack if they have them all. */
    private static ItemStack firstMissing(Player player, List<ItemStack> wanted) {
        for (ItemStack stack : wanted) {
            int needed = wanted.stream().filter(other -> ItemStack.isSameItemSameComponents(other, stack)).mapToInt(ItemStack::getCount).sum();
            int held = player.getInventory().getNonEquipmentItems().stream().filter(other -> ItemStack.isSameItemSameComponents(other, stack)).mapToInt(ItemStack::getCount).sum();
            if (held < needed && held + CarriedStorage.extract(player, stack, needed - held, true) < needed) {
                return stack;
            }
        }
        return ItemStack.EMPTY;
    }

    /** Takes back what the player gained and returns what they spent. */
    private static void settle(Player player, Change change) {
        if (player.hasInfiniteMaterials()) {
            return;
        }
        Inventory inventory = player.getInventory();
        for (ItemStack gained : change.gained()) {
            // The hotbar comes last, because taking from it would change the palette.
            int left = gained.getCount();
            left -= takeFrom(inventory, Inventory.getSelectionSize(), inventory.getNonEquipmentItems().size(), gained, left);
            left -= CarriedStorage.extract(player, gained, left, false);
            takeFrom(inventory, 0, Inventory.getSelectionSize(), gained, left);
        }
        ItemStack refund = change.stored() ? CarriedStorage.insert(player, change.spent()) : change.spent().copy();
        if (!refund.isEmpty() && !inventory.add(refund)) {
            player.drop(refund, false);
        }
    }

    /** Takes up to this many of an item from a range of slots, and returns how many it took. */
    private static int takeFrom(Inventory inventory, int firstSlot, int endSlot, ItemStack wanted, int amount) {
        int left = amount;
        for (int slot = firstSlot; slot < endSlot && left > 0; slot++) {
            ItemStack held = inventory.getNonEquipmentItems().get(slot);
            if (ItemStack.isSameItemSameComponents(held, wanted)) {
                int taken = Math.min(left, held.getCount());
                held.shrink(taken);
                left -= taken;
            }
        }
        return amount - left;
    }
}
