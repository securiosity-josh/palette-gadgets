package com.joshuaberry.palettegadgets.placement;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import com.joshuaberry.palettegadgets.item.PaletteGadgetItem;
import com.joshuaberry.palettegadgets.network.StoredBlocksPayload;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * How many blocks a player has in carried storage. Many mods keep the contents only on the server, so the client can't look for
 * itself. The server tells it about the blocks the held gadget could use, or the preview would stop too early.
 */
public final class StoredBlocks {
    private static final int TICKS_BETWEEN_CHECKS = 5;
    /** What each client was last told, so nothing is sent while nothing changes. Only used on the server. */
    private static final Map<UUID, Map<ResourceLocation, Integer>> SENT = new HashMap<>();
    /** What the server last told us. Only used on the client. */
    private static Map<ResourceLocation, Integer> received = Map.of();

    private StoredBlocks() {}

    public static int count(Player player, ResourceLocation block) {
        return player.level().isClientSide
                ? received.getOrDefault(block, 0)
                : CarriedStorage.count(player, BuiltInRegistries.ITEM.get(block));
    }

    /** Called on the client when the server sends new numbers. */
    public static void receive(Map<ResourceLocation, Integer> counts) {
        received = counts;
    }

    /** Called once per server tick. */
    public static void tick(MinecraftServer server) {
        if (server.getTickCount() % TICKS_BETWEEN_CHECKS != 0) {
            return;
        }
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            Set<ResourceLocation> usable = new HashSet<>();
            boolean holding = false;
            for (InteractionHand hand : InteractionHand.values()) {
                ItemStack tool = player.getItemInHand(hand);
                if (tool.getItem() instanceof PaletteGadgetItem gadget) {
                    holding = true;
                    usable.addAll(gadget.blocksFromAnywhere(tool));
                }
            }
            if (!holding) {
                continue; // nothing is shown, and it will be brought up to date once a gadget is held again
            }
            Map<ResourceLocation, Integer> counts = new HashMap<>();
            for (ResourceLocation block : usable) {
                int count = count(player, block);
                if (count > 0) {
                    counts.put(block, count);
                }
            }
            if (!counts.equals(SENT.put(player.getUUID(), counts))) {
                PacketDistributor.sendToPlayer(player, new StoredBlocksPayload(counts));
            }
        }
    }

    public static void forget(Player player) {
        SENT.remove(player.getUUID());
    }

    public static void clear() {
        SENT.clear();
    }
}
