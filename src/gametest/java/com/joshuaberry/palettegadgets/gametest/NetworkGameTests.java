package com.joshuaberry.palettegadgets.gametest;

import java.util.List;
import java.util.function.BiConsumer;

import com.joshuaberry.palettegadgets.Config;
import com.joshuaberry.palettegadgets.PaletteGadgets;
import com.joshuaberry.palettegadgets.energy.GadgetEnergy;
import com.joshuaberry.palettegadgets.item.GadgetRun;
import com.joshuaberry.palettegadgets.palette.LockedPalette;
import com.joshuaberry.palettegadgets.palette.WeightedEntry;
import com.joshuaberry.palettegadgets.placement.NetworkLinks;
import com.joshuaberry.palettegadgets.placement.StoredBlocks;
import com.joshuaberry.palettegadgets.registry.ModDataComponents;
import com.joshuaberry.palettegadgets.registry.ModItems;
import com.joshuaberry.palettegadgets.undo.UndoHistory;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * Gadgets linked to an ME network. Without AE2 there is nothing to link to, so most of these pass without doing anything.
 * Nothing from AE2 may be used in this class itself, or it couldn't be loaded then.
 */
@GameTestHolder(PaletteGadgets.MOD_ID)
@PrefixGameTestTemplate(false)
public final class NetworkGameTests {
    private static final BlockPos CENTER = new BlockPos(3, 1, 3);
    private static final ItemStack STONE = new ItemStack(Items.STONE);

    /** A gadget linked before AE2 was removed, or linked to something that isn't there. */
    @GameTest(template = "empty")
    public static void brokenLinksDoNoHarm(GameTestHelper helper) {
        Player player = playerWith(helper, Items.STONE);
        ItemStack tool = player.getMainHandItem();
        tool.set(ModDataComponents.NETWORK_LINK, GlobalPos.of(helper.getLevel().dimension(), helper.absolutePos(BlockPos.ZERO)));
        var registries = helper.getLevel().registryAccess();
        helper.assertTrue(ItemStack.matches(tool, ItemStack.parse(registries, tool.save(registries)).orElse(ItemStack.EMPTY)), "Link not saved");
        player.getInventory().setItem(20, new ItemStack(Items.STONE, 5));
        floor(helper, Blocks.GLASS);
        click(helper, player);
        assertCount(helper, "stone placed", 5, blocks(helper, Blocks.STONE));
        helper.assertTrue(NetworkLinks.isAvailable() == ModList.get().isLoaded("ae2"), "Links wrongly available or missing");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void everyGadgetCanBeLinkedInTheAccessPoint(GameTestHelper helper) {
        withNetwork(helper, (network, player) -> {
            for (var gadget : List.of(ModItems.TEXTURISER_GADGET, ModItems.RING_GADGET, ModItems.GRADIENT_GADGET)) {
                ItemStack before = gadget.toStack();
                GadgetEnergy.set(before, 1234);
                ItemStack linked = network.linkInScreen(player, before.copy());
                helper.assertTrue(linked.has(ModDataComponents.NETWORK_LINK), "Not linked: " + linked);
                linked.remove(ModDataComponents.NETWORK_LINK);
                helper.assertTrue(ItemStack.matches(before, linked), "Linking changed more than the link: " + linked);
            }
        });
    }

    /** Takes what is in the inventory and carried storage first. Undoing returns blocks without making any. */
    @GameTest(template = "empty")
    public static void takesBlocksFromTheNetworkLast(GameTestHelper helper) {
        withNetwork(helper, (network, player) -> {
            link(network, player);
            network.add(STONE.copyWithCount(40));
            player.getInventory().setItem(20, STONE.copyWithCount(4));
            ItemStack box = new ItemStack(Items.SHULKER_BOX);
            box.set(DataComponents.CONTAINER, ItemContainerContents.fromItems(List.of(STONE.copyWithCount(6))));
            player.getInventory().setItem(21, box);
            assertCount(helper, "stone the preview counts", 46, StoredBlocks.count(player, ResourceLocation.withDefaultNamespace("stone")));

            floor(helper, Blocks.GLASS);
            click(helper, player);
            assertCount(helper, "stone placed", 25, blocks(helper, Blocks.STONE));
            assertCount(helper, "stone in the network", 40 - 15, network.count(STONE));
            assertCount(helper, "loose stone", 0, player.getInventory().countItem(Items.STONE));

            UndoHistory.undoLast(player);
            assertCount(helper, "blocks left", 0, blocks(helper, Blocks.STONE));
            int loose = player.getInventory().countItem(Items.STONE);
            int boxed = player.getInventory().getItem(21).get(DataComponents.CONTAINER).nonEmptyStream().mapToInt(ItemStack::getCount).sum();
            assertCount(helper, "stone in total after undo", 50, network.count(STONE) + loose + boxed);
            assertCount(helper, "loose stone after undo", 4, loose);
        });
    }

    @GameTest(template = "empty")
    public static void dropsGoIntoTheNetworkIfItHasThem(GameTestHelper helper) {
        withNetwork(helper, (network, player) -> {
            link(network, player);
            ItemStack andesite = new ItemStack(Items.ANDESITE);
            network.add(STONE.copyWithCount(64));
            floor(helper, Blocks.ANDESITE);
            click(helper, player);
            assertCount(helper, "andesite in a network without any", 0, network.count(andesite));
            assertCount(helper, "loose andesite", 25, player.getInventory().countItem(Items.ANDESITE));

            player.getInventory().clearOrCountMatchingItems(stack -> stack.is(Items.ANDESITE), -1, player.inventoryMenu.getCraftSlots());
            network.add(andesite);
            floor(helper, Blocks.ANDESITE);
            click(helper, player);
            assertCount(helper, "andesite in the network", 26, network.count(andesite));
            assertCount(helper, "loose andesite, second time", 0, player.getInventory().countItem(Items.ANDESITE));
            assertCount(helper, "stone in the network", 14, network.count(STONE));

            UndoHistory.undoLast(player);
            assertCount(helper, "andesite after undo", 1, network.count(andesite));
            assertCount(helper, "andesite floor after undo", 49, blocks(helper, Blocks.ANDESITE));
            assertCount(helper, "stone after undo", 39, network.count(STONE));
        });
    }

    /** Blocks with a custom name are used too, after the plain ones, just like from the inventory. */
    @GameTest(template = "empty")
    public static void usesRenamedBlocks(GameTestHelper helper) {
        withNetwork(helper, (network, player) -> {
            link(network, player);
            ItemStack named = STONE.copyWithCount(10);
            named.set(DataComponents.CUSTOM_NAME, Component.literal("Rock"));
            network.add(named);
            network.add(STONE.copyWithCount(20));
            floor(helper, Blocks.GLASS);
            click(helper, player);
            assertCount(helper, "stone placed", 25, blocks(helper, Blocks.STONE));
            assertCount(helper, "plain stone left", 0, network.count(STONE));
            assertCount(helper, "renamed stone left", 5, network.count(named));
        });
    }

    @GameTest(template = "empty")
    public static void needsALinkAndToBeInRange(GameTestHelper helper) {
        withNetwork(helper, (network, player) -> {
            network.add(STONE.copyWithCount(64));
            floor(helper, Blocks.GLASS);
            click(helper, player);
            assertCount(helper, "stone placed without a link", 0, blocks(helper, Blocks.STONE));

            link(network, player);
            assertStatus(helper, player, NetworkLinks.Status.CONNECTED);
            Vec3 near = player.position();
            player.setPos(near.add(0, 100, 0));
            assertStatus(helper, player, NetworkLinks.Status.OUT_OF_RANGE);
            click(helper, player);
            assertCount(helper, "stone placed from too far away", 0, blocks(helper, Blocks.STONE));
            player.setPos(near);
            click(helper, player);
            assertCount(helper, "stone placed", 25, blocks(helper, Blocks.STONE));

            network.removeAccessPoint();
            assertStatus(helper, player, NetworkLinks.Status.OFFLINE);
        });
    }

    @GameTest(template = "empty")
    public static void needsPower(GameTestHelper helper) {
        if (!ModList.get().isLoaded("ae2")) {
            helper.succeed();
            return;
        }
        Ae2TestNetwork network = new Ae2TestNetwork(helper);
        Player player = playerWith(helper, Items.STONE);
        helper.startSequence().thenWaitUntil(network::assertReady).thenExecute(() -> {
            network.add(STONE.copyWithCount(64));
            link(network, player);
            network.cutPower();
        }).thenWaitUntil(() -> assertStatus(helper, player, NetworkLinks.Status.OFFLINE)).thenExecute(() -> {
            floor(helper, Blocks.GLASS);
            click(helper, player);
            assertCount(helper, "stone placed without power", 0, blocks(helper, Blocks.STONE));
        }).thenSucceed();
    }

    private static void withNetwork(GameTestHelper helper, BiConsumer<Ae2TestNetwork, Player> test) {
        if (!ModList.get().isLoaded("ae2")) {
            helper.succeed();
            return;
        }
        Ae2TestNetwork network = new Ae2TestNetwork(helper);
        helper.startSequence().thenWaitUntil(network::assertReady)
                .thenExecute(() -> test.accept(network, playerWith(helper, Items.STONE))).thenSucceed();
    }

    private static void link(Ae2TestNetwork network, Player player) {
        player.setItemInHand(InteractionHand.MAIN_HAND, network.linkInScreen(player, player.getMainHandItem().copy()));
    }

    /** A survival player with a 5x5 Texturiser locked to one block, and nothing else. */
    private static Player playerWith(GameTestHelper helper, Item block) {
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        player.setPos(Vec3.atBottomCenterOf(helper.absolutePos(CENTER.above())));
        ItemStack tool = ModItems.TEXTURISER_GADGET.toStack();
        tool.set(ModDataComponents.AREA, 5);
        tool.set(ModDataComponents.LOCKED_PALETTE, new LockedPalette(List.of(new WeightedEntry<>(LockedPalette.idOf(new ItemStack(block)), 1))));
        GadgetEnergy.set(tool, Config.toolCapacity());
        player.getInventory().setItem(0, tool);
        return player;
    }

    private static void floor(GameTestHelper helper, Block block) {
        BlockPos.betweenClosed(0, 1, 0, 6, 1, 6).forEach(pos -> helper.setBlock(pos, block));
    }

    private static void click(GameTestHelper helper, Player player) {
        BlockPos pos = helper.absolutePos(CENTER);
        player.getMainHandItem().useOn(new UseOnContext(player, InteractionHand.MAIN_HAND,
                new BlockHitResult(Vec3.atCenterOf(pos).add(0, 0.5, 0), Direction.UP, pos, false)));
        GadgetRun.finish(player);
    }

    private static int blocks(GameTestHelper helper, Block block) {
        return (int) BlockPos.betweenClosedStream(0, 1, 0, 6, 1, 6).filter(pos -> helper.getBlockState(pos).is(block)).count();
    }

    private static void assertStatus(GameTestHelper helper, Player player, NetworkLinks.Status expected) {
        helper.assertTrue(StoredBlocks.network(player) == expected, "Expected " + expected + ", got " + StoredBlocks.network(player));
    }

    private static void assertCount(GameTestHelper helper, String what, int expected, int actual) {
        helper.assertTrue(expected == actual, what + ": expected " + expected + ", got " + actual);
    }
}
