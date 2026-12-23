package com.joshuaberry.palettegadgets.palette;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

import com.joshuaberry.palettegadgets.placement.FoundBlock;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import io.netty.buffer.ByteBuf;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.ExtraCodecs;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

/**
 * A remembered set of blocks and their ratio, which stays the same however many of each are left.
 *
 * <p>Blocks are stored by id rather than as items. If a mod is removed from a modpack, an id that no longer exists
 * still loads, whereas a missing item would make Minecraft fail to load the whole tool.
 */
public record LockedPalette(List<WeightedEntry<ResourceLocation>> entries) {
    private static final Codec<WeightedEntry<ResourceLocation>> ENTRY_CODEC = RecordCodecBuilder.create(instance -> instance.group(
            ResourceLocation.CODEC.fieldOf("block").forGetter(WeightedEntry::value),
            ExtraCodecs.POSITIVE_INT.fieldOf("weight").forGetter(WeightedEntry::weight)
    ).apply(instance, WeightedEntry::new));

    private static final StreamCodec<ByteBuf, WeightedEntry<ResourceLocation>> ENTRY_STREAM_CODEC = StreamCodec.composite(
            ResourceLocation.STREAM_CODEC, WeightedEntry::value,
            ByteBufCodecs.VAR_INT, WeightedEntry::weight,
            WeightedEntry::new);

    public static final Codec<LockedPalette> CODEC = ENTRY_CODEC.listOf().xmap(LockedPalette::new, LockedPalette::entries);
    public static final StreamCodec<ByteBuf, LockedPalette> STREAM_CODEC =
            ENTRY_STREAM_CODEC.apply(ByteBufCodecs.list()).map(LockedPalette::new, LockedPalette::entries);

    public LockedPalette {
        entries = List.copyOf(entries); // data components must be immutable
    }

    /** Remembers the hotbar's current ratio. Slots with the same block are added together. */
    public static LockedPalette capture(Inventory inventory) {
        Map<ResourceLocation, Integer> weights = new LinkedHashMap<>();
        for (WeightedEntry<ItemStack> entry : HotbarPalette.read(inventory)) {
            weights.merge(idOf(entry.value()), entry.weight(), Integer::sum);
        }
        List<WeightedEntry<ResourceLocation>> entries = new ArrayList<>();
        weights.forEach((id, weight) -> entries.add(new WeightedEntry<>(id, weight)));
        return new LockedPalette(entries);
    }

    /** Finds a stack of the given block in the hotbar. */
    public static Optional<ItemStack> findInHotbar(Inventory inventory, ResourceLocation block) {
        return HotbarPalette.read(inventory).stream()
                .map(WeightedEntry::value)
                .filter(stack -> idOf(stack).equals(block))
                .findFirst();
    }

    /** The first block of this palette that the player isn't carrying anywhere, or empty if they have them all. */
    public Optional<ResourceLocation> firstMissing(Player player) {
        return entries.stream()
                .map(WeightedEntry::value)
                .filter(block -> !FoundBlock.isAvailable(player, block))
                .findFirst();
    }

    public Set<ResourceLocation> blocks() {
        return entries.stream().map(WeightedEntry::value).collect(Collectors.toSet());
    }

    /** One line per block, such as "67% Stone". */
    public List<Component> describe() {
        int total = entries.stream().mapToInt(WeightedEntry::weight).sum();
        List<Component> lines = new ArrayList<>();
        for (WeightedEntry<ResourceLocation> entry : entries) {
            long percent = Math.round(100.0 * entry.weight() / total);
            lines.add(Component.translatable("tooltip.palettegadgets.palette_entry", percent, nameOf(entry.value())));
        }
        return lines;
    }

    public static Component nameOf(ResourceLocation block) {
        return BuiltInRegistries.ITEM.getOptional(block)
                .map(item -> item.getDescription())
                .orElseGet(() -> Component.literal(block.toString())); // its mod was removed
    }

    public static ResourceLocation idOf(ItemStack stack) {
        return BuiltInRegistries.ITEM.getKey(stack.getItem());
    }
}
