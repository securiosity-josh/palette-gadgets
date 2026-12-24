package com.joshuaberry.palettegadgets.placement;

import java.util.Locale;
import java.util.Optional;

import com.joshuaberry.palettegadgets.item.PaletteGadgetItem;
import com.joshuaberry.palettegadgets.registry.ModDataComponents;

import net.minecraft.core.GlobalPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

/**
 * Connects gadgets to a storage network of another mod. That mod may not be installed, so nothing here mentions it. If it is,
 * a class in the compat package calls {@link #install}.
 */
public final class NetworkLinks {
    public enum Status {
        /** The held gadget isn't linked, or the other mod isn't installed. */
        UNLINKED,
        CONNECTED,
        OUT_OF_RANGE,
        /** Without power, not loaded, or gone. */
        OFFLINE;

        /** Why the network can't be used, for a linked gadget. */
        Optional<Component> problem() {
            return switch (this) {
                case UNLINKED, CONNECTED -> Optional.empty();
                case OUT_OF_RANGE, OFFLINE -> Optional.of(text());
            };
        }

        public Component text() {
            return Component.translatable("message.palettegadgets.network." + name().toLowerCase(Locale.ROOT));
        }
    }

    /** @param storage what is in the network, only if connected */
    public record Connection(Status status, Optional<ItemStorage> storage) {
        private static final Connection UNLINKED = new Connection(Status.UNLINKED, Optional.empty());

        public static Connection failed(Status status) {
            return new Connection(status, Optional.empty());
        }
    }

    /** Implemented for a specific mod. */
    public interface Provider {
        /** @param link the position the gadget is linked to, which may have changed since */
        Connection connect(Player player, GlobalPos link);
    }

    private static Provider provider;

    private NetworkLinks() {}

    public static void install(Provider newProvider) {
        provider = newProvider;
    }

    /** Whether there is a mod to link to at all. */
    public static boolean isAvailable() {
        return provider != null;
    }

    /** The network of the gadget the player is holding. Looked up again every time, because anything can change. Server only. */
    static Connection of(Player player) {
        if (provider != null) {
            for (InteractionHand hand : InteractionHand.values()) {
                ItemStack tool = player.getItemInHand(hand);
                if (tool.getItem() instanceof PaletteGadgetItem) { // like everywhere else, only the first gadget counts
                    GlobalPos link = tool.get(ModDataComponents.NETWORK_LINK);
                    return link == null ? Connection.UNLINKED : provider.connect(player, link);
                }
            }
        }
        return Connection.UNLINKED;
    }

    /** Adds to a message about missing blocks that the network couldn't be reached, if that may be why. Works on both sides. */
    public static Component explain(Player player, Component message) {
        return StoredBlocks.network(player).problem()
                .<Component>map(problem -> Component.translatable("message.palettegadgets.network.problem", message, problem))
                .orElse(message);
    }
}
