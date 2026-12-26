package com.joshuaberry.palettegadgets.gametest;

import com.mojang.brigadier.exceptions.CommandSyntaxException;

import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.nbt.TagParser;
import net.minecraft.resources.RegistryOps;
import net.minecraft.world.item.ItemStack;

/** Saving and loading items the way worlds do. */
final class TestItems {
    private TestItems() {}

    static ItemStack saveAndLoad(GameTestHelper helper, ItemStack stack) {
        return load(helper, ItemStack.CODEC.encodeStart(ops(helper), stack).getOrThrow());
    }

    static ItemStack load(GameTestHelper helper, String saved) throws CommandSyntaxException {
        return load(helper, TagParser.parseCompoundFully(saved));
    }

    private static ItemStack load(GameTestHelper helper, Tag saved) {
        return ItemStack.CODEC.parse(ops(helper), saved).result().orElse(ItemStack.EMPTY);
    }

    private static RegistryOps<Tag> ops(GameTestHelper helper) {
        return helper.getLevel().registryAccess().createSerializationContext(NbtOps.INSTANCE);
    }
}
