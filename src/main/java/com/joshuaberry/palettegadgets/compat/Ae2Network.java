package com.joshuaberry.palettegadgets.compat;

import java.util.List;
import java.util.Optional;
import java.util.stream.Stream;
import java.util.stream.StreamSupport;

import com.joshuaberry.palettegadgets.item.PaletteGadgetItem;
import com.joshuaberry.palettegadgets.placement.FoundBlock;
import com.joshuaberry.palettegadgets.placement.ItemStorage;
import com.joshuaberry.palettegadgets.placement.NetworkLinks;
import com.joshuaberry.palettegadgets.registry.ModDataComponents;
import com.joshuaberry.palettegadgets.registry.ModItems;

import appeng.api.config.Actionable;
import appeng.api.config.FuzzyMode;
import appeng.api.features.GridLinkables;
import appeng.api.features.IGridLinkableHandler;
import appeng.api.implementations.blockentities.IWirelessAccessPoint;
import appeng.api.networking.IGrid;
import appeng.api.networking.security.IActionSource;
import appeng.api.stacks.AEItemKey;
import appeng.api.storage.StorageHelper;
import net.minecraft.core.GlobalPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/**
 * Lets gadgets use the blocks in an Applied Energistics 2 network, after linking them in a Wireless Access Point, just like AE2's
 * own wireless terminals.
 *
 * <p>AE2 is optional. Java only loads a class when it is first used, so as long as nothing touches this one without
 * checking that AE2 is installed, its absence does no harm. Only this class may use anything from AE2.
 */
public final class Ae2Network implements NetworkLinks.Provider {
    private Ae2Network() {}

    /** Only call this if AE2 is installed, and once all items are registered. */
    public static void install() {
        // This is what makes the access point's slot accept our items.
        IGridLinkableHandler handler = new IGridLinkableHandler() {
            @Override
            public boolean canLink(ItemStack stack) {
                return stack.getItem() instanceof PaletteGadgetItem;
            }

            @Override
            public void link(ItemStack stack, GlobalPos pos) {
                // Our own component, not AE2's, so that the gadget can still be loaded if AE2 is removed.
                stack.set(ModDataComponents.NETWORK_LINK, pos);
            }

            @Override
            public void unlink(ItemStack stack) {
                stack.remove(ModDataComponents.NETWORK_LINK);
            }
        };
        ModItems.ITEMS.getEntries().stream().map(entry -> entry.get()).filter(PaletteGadgetItem.class::isInstance)
                .forEach(gadget -> GridLinkables.register(gadget, handler));
        NetworkLinks.install(new Ae2Network());
    }

    @Override
    public NetworkLinks.Connection connect(Player player, GlobalPos link) {
        ServerLevel level = player.level() instanceof ServerLevel here ? here.getServer().getLevel(link.dimension()) : null;
        // Check that it is loaded first, because looking at the block would load it.
        if (level == null || !level.isLoaded(link.pos()) || !(level.getBlockEntity(link.pos()) instanceof IWirelessAccessPoint linked)) {
            return NetworkLinks.Connection.failed(NetworkLinks.Status.OFFLINE);
        }
        IGrid grid = linked.getGrid();
        if (grid == null || !grid.getEnergyService().isNetworkPowered()) {
            return NetworkLinks.Connection.failed(NetworkLinks.Status.OFFLINE);
        }
        return accessPointsOf(grid).filter(point -> isInRange(player, point)).findFirst()
                .map(point -> new NetworkLinks.Connection(NetworkLinks.Status.CONNECTED,
                        Optional.of(new Contents(grid, IActionSource.ofPlayer(player, point)))))
                .orElseGet(() -> NetworkLinks.Connection.failed(NetworkLinks.Status.OUT_OF_RANGE));
    }

    /** Any access point of the network will do, not only the one the gadget was linked in. The same goes for AE2's terminals. */
    private static Stream<IWirelessAccessPoint> accessPointsOf(IGrid grid) {
        return StreamSupport.stream(grid.getMachineClasses().spliterator(), false)
                .filter(IWirelessAccessPoint.class::isAssignableFrom)
                .flatMap(type -> grid.getMachines(type).stream()).map(IWirelessAccessPoint.class::cast);
    }

    private static boolean isInRange(Player player, IWirelessAccessPoint point) {
        double range = point.getRange(); // more with Wireless Boosters
        return point.isActive() && point.getLocation().getLevel() == player.level()
                && point.getLocation().getPos().distToLowCornerSqr(player.getX(), player.getY(), player.getZ()) < range * range;
    }

    /** Everything goes through AE2's own methods for players, so it costs the network power and respects its rules. */
    private record Contents(IGrid grid, IActionSource source) implements ItemStorage {
        @Override
        public ItemStack insert(ItemStack stack) {
            AEItemKey key = AEItemKey.of(stack);
            return key == null || extract(stack, 1, true) == 0 ? stack.copy() : put(stack);
        }

        /** Also starts a new entry. For blocks that came from here. */
        private ItemStack put(ItemStack stack) {
            long added = StorageHelper.poweredInsert(grid.getEnergyService(), grid.getStorageService().getInventory(),
                    AEItemKey.of(stack), stack.getCount(), source);
            return stack.copyWithCount(stack.getCount() - (int) added);
        }

        @Override
        public int extract(ItemStack wanted, int amount, boolean simulate) {
            AEItemKey key = AEItemKey.of(wanted);
            return key == null || amount <= 0 ? 0 : (int) StorageHelper.poweredExtraction(grid.getEnergyService(),
                    grid.getStorageService().getInventory(), key, amount, source, simulate ? Actionable.SIMULATE : Actionable.MODULATE);
        }

        @Override
        public Optional<FoundBlock> take(Item item) {
            for (AEItemKey key : variantsOf(item)) {
                if (extract(key.getReadOnlyStack(), 1, false) == 1) {
                    return Optional.of(new FoundBlock(key.toStack(), this::put));
                }
            }
            return Optional.empty();
        }

        /** Asks the storage itself, because AE2's list of its contents is only brought up to date once per tick. */
        @Override
        public long count(Item item) {
            return variantsOf(item).stream().mapToLong(key -> grid.getStorageService().getInventory()
                    .extract(key, Integer.MAX_VALUE, Actionable.SIMULATE, source)).sum();
        }

        /** The plain item first, then ones with a custom name and so on. */
        private List<AEItemKey> variantsOf(Item item) {
            AEItemKey plain = AEItemKey.of(item);
            return Stream.concat(Stream.of(plain), grid.getStorageService().getCachedInventory().findFuzzy(plain, FuzzyMode.IGNORE_ALL)
                    .stream().map(entry -> (AEItemKey) entry.getKey())).distinct().toList();
        }
    }
}
