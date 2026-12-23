package com.joshuaberry.palettegadgets.gametest;

import java.util.List;
import java.util.function.Function;

import com.joshuaberry.palettegadgets.Config;
import com.joshuaberry.palettegadgets.PaletteGadgets;
import com.joshuaberry.palettegadgets.energy.GadgetEnergy;
import com.joshuaberry.palettegadgets.item.GadgetRun;
import com.joshuaberry.palettegadgets.item.GadgetSettings;
import com.joshuaberry.palettegadgets.item.PaletteGadgetItem;
import com.joshuaberry.palettegadgets.palette.ClumpedPicker;
import com.joshuaberry.palettegadgets.palette.Clumping;
import com.joshuaberry.palettegadgets.palette.WeightedEntry;
import com.joshuaberry.palettegadgets.registry.ModDataComponents;
import com.joshuaberry.palettegadgets.registry.ModItems;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** Clumping inside the game. The proportions are checked in ClumpedPickerTest, which can use far more blocks. */
@GameTestHolder(PaletteGadgets.MOD_ID)
@PrefixGameTestTemplate(false)
public final class ClumpingGameTests {
    /** Two clicks side by side, following the hotbar and then with a locked pattern. */
    @GameTest(template = "empty")
    public static void separateClicksJoinUp(GameTestHelper helper) {
        check(helper, false);
        check(helper, true);
        helper.succeed();
    }

    /** Every block must be the one its position calls for, no matter which click placed it. */
    private static void check(GameTestHelper helper, boolean locked) {
        BlockPos.betweenClosed(0, 1, 0, 6, 1, 6).forEach(pos -> helper.setBlock(pos, Blocks.STONE));
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        player.getAbilities().instabuild = true; // so the stacks, and with them the odds, stay the same
        ItemStack tool = ModItems.TEXTURISER_GADGET.toStack();
        GadgetEnergy.set(tool, Config.toolCapacity());
        player.getInventory().setItem(0, tool);
        player.getInventory().setItem(1, new ItemStack(Items.GOLD_BLOCK, 48));
        player.getInventory().setItem(2, new ItemStack(Items.IRON_BLOCK, 16));
        PaletteGadgetItem.applySettings(player, tool, GadgetSettings.of(tool).withArea(3).withClumping(Clumping.LOW).withLocked(locked));

        click(helper, player, new BlockPos(1, 1, 3));
        click(helper, player, new BlockPos(4, 1, 3));
        List<WeightedEntry<String>> mix = List.of(
                new WeightedEntry<>("minecraft:gold_block", 48), new WeightedEntry<>("minecraft:iron_block", 16));
        for (BlockPos pos : BlockPos.betweenClosed(0, 1, 2, 5, 1, 4)) {
            String expected = ClumpedPicker.pick(mix, Function.identity(), helper.absolutePos(pos), Clumping.LOW.scale()).orElseThrow();
            String actual = BuiltInRegistries.BLOCK.getKey(helper.getBlockState(pos).getBlock()).toString();
            helper.assertTrue(expected.equals(actual), "At " + pos + ": expected " + expected + ", got " + actual);
        }
    }

    @GameTest(template = "empty")
    public static void clumpingSurvivesSaving(GameTestHelper helper) {
        ItemStack tool = ModItems.TEXTURISER_GADGET.toStack();
        helper.assertTrue(GadgetSettings.of(tool).clumping() == Clumping.OFF, "Should be off by default");
        tool.set(ModDataComponents.CLUMPING, Clumping.HIGH);
        var registries = helper.getLevel().registryAccess();
        ItemStack loaded = ItemStack.parse(registries, tool.save(registries)).orElse(ItemStack.EMPTY);
        helper.assertTrue(GadgetSettings.of(loaded).clumping() == Clumping.HIGH, "Got " + loaded);
        helper.succeed();
    }

    private static void click(GameTestHelper helper, Player player, BlockPos pos) {
        BlockPos absolute = helper.absolutePos(pos);
        player.getMainHandItem().useOn(new UseOnContext(player, InteractionHand.MAIN_HAND,
                new BlockHitResult(Vec3.atCenterOf(absolute).relative(Direction.UP, 0.5), Direction.UP, absolute, false)));
        GadgetRun.finish(player);
    }
}
