package com.joshuaberry.palettegadgets.gametest;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

import com.joshuaberry.palettegadgets.Config;
import com.joshuaberry.palettegadgets.PaletteGadgets;
import com.joshuaberry.palettegadgets.energy.GadgetEnergy;
import com.joshuaberry.palettegadgets.item.AnchoredGadgetItem;
import com.joshuaberry.palettegadgets.item.GadgetRun;
import com.joshuaberry.palettegadgets.item.PaletteGadgetItem;
import com.joshuaberry.palettegadgets.item.RingSettings;
import com.joshuaberry.palettegadgets.palette.Clumping;
import com.joshuaberry.palettegadgets.palette.LockedPalette;
import com.joshuaberry.palettegadgets.palette.WeightedEntry;
import com.joshuaberry.palettegadgets.registry.ModDataComponents;
import com.joshuaberry.palettegadgets.registry.ModItems;

import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** The preview must show exactly what a click does: the same blocks, facing the same way, in the same places. */
@GameTestHolder(PaletteGadgets.MOD_ID)
@PrefixGameTestTemplate(false)
public final class PreviewGameTests {
    private static final BlockPos CENTER = new BlockPos(3, 1, 3);

    @GameTest(template = "empty")
    public static void matchesTheHotbarMix(GameTestHelper helper) {
        for (Clumping clumping : List.of(Clumping.OFF, Clumping.LOW)) {
            check(helper, "plenty, " + clumping, 25, player -> {
                hotbar(player, new ItemStack(Items.STONE, 40), new ItemStack(Items.DIRT, 20), new ItemStack(Items.STONE, 10));
                player.getMainHandItem().set(ModDataComponents.CLUMPING, clumping);
            });
            // The odds change with every block used, and the last ones are certain.
            check(helper, "runs out, " + clumping, 12, player -> {
                hotbar(player, new ItemStack(Items.STONE, 7), new ItemStack(Items.DIRT, 5));
                player.getMainHandItem().set(ModDataComponents.CLUMPING, clumping);
            });
        }
        check(helper, "creative", 25, player -> {
            hotbar(player, new ItemStack(Items.STONE, 1), new ItemStack(Items.DIRT, 1));
            player.getAbilities().instabuild = true;
        });
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void matchesTheWayBlocksFace(GameTestHelper helper) {
        check(helper, "stairs and logs", 25, player -> {
            hotbar(player, new ItemStack(Items.OAK_STAIRS, 40), new ItemStack(Items.OAK_LOG, 40), new ItemStack(Items.OAK_SLAB, 40));
            player.setYRot(90);
        });
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void matchesALockedPattern(GameTestHelper helper) {
        LockedPalette palette = new LockedPalette(List.of(
                new WeightedEntry<>(ResourceLocation.withDefaultNamespace("stone"), 2),
                new WeightedEntry<>(ResourceLocation.withDefaultNamespace("dirt"), 1)));
        check(helper, "refilled from the inventory", 25, player -> {
            hotbar(player, new ItemStack(Items.STONE, 2), new ItemStack(Items.DIRT, 1));
            player.getInventory().setItem(20, new ItemStack(Items.STONE, 64));
            player.getInventory().setItem(21, new ItemStack(Items.DIRT, 64));
            player.getMainHandItem().set(ModDataComponents.LOCKED_PALETTE, palette);
        });
        check(helper, "one block runs out", -1, player -> {
            hotbar(player, new ItemStack(Items.STONE, 64), new ItemStack(Items.DIRT, 3));
            player.getMainHandItem().set(ModDataComponents.LOCKED_PALETTE, palette);
        });
        check(helper, "one block missing", 0, player -> {
            hotbar(player, new ItemStack(Items.STONE, 64));
            player.getMainHandItem().set(ModDataComponents.LOCKED_PALETTE, palette);
        });
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void matchesThePickedBlock(GameTestHelper helper) {
        check(helper, "not enough", 9, player -> {
            player.getMainHandItem().set(ModDataComponents.RANDOM, false);
            player.getMainHandItem().set(ModDataComponents.SELECTED_BLOCK, ResourceLocation.withDefaultNamespace("stone"));
            player.getInventory().setItem(20, new ItemStack(Items.STONE, 9));
        });
        check(helper, "nothing picked", 0, player -> player.getMainHandItem().set(ModDataComponents.RANDOM, false));
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void stopsWhereThePowerDoes(GameTestHelper helper) {
        check(helper, "power for 6", 6, player -> {
            hotbar(player, new ItemStack(Items.STONE, 64), new ItemStack(Items.DIRT, 64));
            GadgetEnergy.set(player.getMainHandItem(), 6 * Config.exchangeCost() + 1);
        });
        helper.succeed();
    }

    /** Torches can't replace a floor, and glass is already there. Neither is used up, so they must not count. */
    @GameTest(template = "empty")
    public static void leavesOutWhatWontChange(GameTestHelper helper) {
        check(helper, "torches and glass", -1, player -> {
            hotbar(player, new ItemStack(Items.STONE, 6), new ItemStack(Items.TORCH, 6), new ItemStack(Items.GLASS, 6), new ItemStack(Items.DIRT, 2));
            player.getMainHandItem().set(ModDataComponents.FUZZY, true);
        });
        helper.succeed();
    }

    /** The same until you click, and then a new mix. */
    @GameTest(template = "empty")
    public static void everyClickIsDifferent(GameTestHelper helper) {
        floor(helper);
        ItemStack tool = ModItems.TEXTURISER_GADGET.toStack();
        tool.set(ModDataComponents.AREA, 5);
        Player player = playerWith(helper, tool);
        player.getAbilities().instabuild = true;
        hotbar(player, new ItemStack(Items.STONE, 32), new ItemStack(Items.DIRT, 32));
        Map<BlockPos, BlockState> first = preview(player);
        helper.assertTrue(first.equals(preview(player)), "The preview changed by itself");
        use(helper, player);
        floor(helper);
        helper.assertTrue(!first.equals(preview(player)), "The next click would give the same mix");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void matchesARing(GameTestHelper helper) {
        for (boolean locked : List.of(false, true)) {
            floor(helper);
            Player player = playerWith(helper, ModItems.RING_GADGET.toStack());
            hotbar(player, new ItemStack(Items.STONE, 64), new ItemStack(Items.DIRT, 64));
            ItemStack tool = player.getMainHandItem();
            tool.set(ModDataComponents.RING, new RingSettings(7, 1, 2, false));
            tool.set(ModDataComponents.RING_CENTER, GlobalPos.of(helper.getLevel().dimension(), helper.absolutePos(CENTER.above())));
            if (locked) {
                tool.set(ModDataComponents.LOCKED_PALETTE, LockedPalette.capture(player.getInventory()));
            }
            AnchoredGadgetItem gadget = (AnchoredGadgetItem) tool.getItem();
            AnchoredGadgetItem.Forecast forecast = gadget.forecast(player, InteractionHand.MAIN_HAND, tool);
            compare(helper, "ring, locked " + locked, forecast.blocks(), player,
                    gadget.previewBlocks(player, InteractionHand.MAIN_HAND, tool, forecast.plan()));
            BlockPos.betweenClosed(0, 2, 0, 6, 5, 6).forEach(pos -> helper.setBlock(pos, Blocks.AIR));
        }
        helper.succeed();
    }

    /** Compares the preview with a real click. {@code expected} is how many blocks should change, or -1 for some but not all. */
    private static void check(GameTestHelper helper, String what, int expected, Consumer<Player> setUp) {
        floor(helper);
        ItemStack tool = ModItems.TEXTURISER_GADGET.toStack();
        tool.set(ModDataComponents.AREA, 5);
        Player player = playerWith(helper, tool);
        setUp.accept(player);
        compare(helper, what, expected, player, preview(player));
    }

    private static void compare(GameTestHelper helper, String what, int expected, Player player, Map<BlockPos, BlockState> preview) {
        Map<BlockPos, BlockState> before = world(helper);
        use(helper, player);
        Map<BlockPos, BlockState> changed = world(helper);
        changed.entrySet().removeIf(entry -> entry.getValue().equals(before.get(entry.getKey())));
        helper.assertTrue(changed.equals(preview), what + ": showed " + preview + ", got " + changed);
        helper.assertTrue(expected < 0 ? !changed.isEmpty() && changed.size() < 25 : changed.size() == expected,
                what + ": expected " + expected + " blocks, got " + changed.size());
    }

    private static Map<BlockPos, BlockState> preview(Player player) {
        ItemStack tool = player.getMainHandItem();
        PaletteGadgetItem gadget = (PaletteGadgetItem) tool.getItem();
        return gadget.previewBlocks(player, InteractionHand.MAIN_HAND, tool, gadget.previewTargets(player, InteractionHand.MAIN_HAND, tool));
    }

    private static void use(GameTestHelper helper, Player player) {
        player.getMainHandItem().use(helper.getLevel(), player, InteractionHand.MAIN_HAND);
        GadgetRun.finish(player);
    }

    private static Map<BlockPos, BlockState> world(GameTestHelper helper) {
        Map<BlockPos, BlockState> found = new HashMap<>();
        for (BlockPos pos : BlockPos.betweenClosed(0, 0, 0, 6, 6, 6)) {
            found.put(helper.absolutePos(pos), helper.getBlockState(pos));
        }
        return found;
    }

    private static void floor(GameTestHelper helper) {
        for (Block block : List.of(Blocks.STONE, Blocks.GLASS)) { // resets slabs and stairs completely
            BlockPos.betweenClosed(0, 1, 0, 6, 1, 6).forEach(pos -> helper.setBlock(pos, block));
        }
    }

    private static void hotbar(Player player, ItemStack... blocks) {
        for (int i = 0; i < blocks.length; i++) {
            player.getInventory().setItem(i + 1, blocks[i]);
        }
    }

    /** A survival player on the middle of the floor, looking down at it. */
    private static Player playerWith(GameTestHelper helper, ItemStack tool) {
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        Vec3 stand = Vec3.atBottomCenterOf(helper.absolutePos(CENTER.above()));
        player.moveTo(stand.x, stand.y, stand.z, 0, 90);
        GadgetEnergy.set(tool, Config.toolCapacity());
        player.getInventory().setItem(0, tool);
        return player;
    }
}
