package com.joshuaberry.palettegadgets.palette;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;

/** The palettes a player has saved on a tool, by name. Any tool can have them. */
public record SavedPalettes(List<Entry> entries) {
    public static final int MAX_PALETTES = 16;
    public static final int MAX_NAME_LENGTH = 20;
    public static final SavedPalettes EMPTY = new SavedPalettes(List.of());

    public record Entry(String name, LockedPalette palette) {}

    private static final Codec<Entry> ENTRY_CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Codec.STRING.fieldOf("name").forGetter(Entry::name),
            LockedPalette.CODEC.fieldOf("blocks").forGetter(Entry::palette)
    ).apply(instance, Entry::new));
    private static final StreamCodec<ByteBuf, Entry> ENTRY_STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.STRING_UTF8, Entry::name,
            LockedPalette.STREAM_CODEC, Entry::palette,
            Entry::new);

    public static final Codec<SavedPalettes> CODEC = ENTRY_CODEC.listOf().xmap(SavedPalettes::new, SavedPalettes::entries);
    public static final StreamCodec<ByteBuf, SavedPalettes> STREAM_CODEC =
            ENTRY_STREAM_CODEC.apply(ByteBufCodecs.list()).map(SavedPalettes::new, SavedPalettes::entries);

    public SavedPalettes {
        entries = List.copyOf(entries); // data components must be immutable
    }

    /** What a name is saved as. Empty if there is nothing left of it. */
    public static String cleanName(String name) {
        String stripped = name.strip();
        return stripped.length() <= MAX_NAME_LENGTH ? stripped : stripped.substring(0, MAX_NAME_LENGTH).strip();
    }

    public List<String> names() {
        return entries.stream().map(Entry::name).toList();
    }

    public Optional<LockedPalette> find(String name) {
        return entries.stream().filter(entry -> entry.name().equals(name)).map(Entry::palette).findFirst();
    }

    /** Adds a palette, or replaces the one with the same name. Returns empty if there is no room for another. */
    public Optional<SavedPalettes> with(String name, LockedPalette palette) {
        List<Entry> changed = new ArrayList<>(entries);
        int existing = names().indexOf(name);
        if (existing >= 0) {
            changed.set(existing, new Entry(name, palette));
        } else if (changed.size() < MAX_PALETTES) {
            changed.add(new Entry(name, palette));
        } else {
            return Optional.empty();
        }
        return Optional.of(new SavedPalettes(changed));
    }

    public SavedPalettes without(String name) {
        return new SavedPalettes(entries.stream().filter(entry -> !entry.name().equals(name)).toList());
    }
}
