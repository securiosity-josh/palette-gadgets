package com.joshuaberry.palettegadgets.item;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.SplittableRandom;
import java.util.function.Function;

import com.joshuaberry.palettegadgets.Config;
import com.joshuaberry.palettegadgets.energy.GadgetEnergy;
import com.joshuaberry.palettegadgets.palette.ClumpedPicker;
import com.joshuaberry.palettegadgets.palette.Clumping;
import com.joshuaberry.palettegadgets.palette.HotbarPalette;
import com.joshuaberry.palettegadgets.palette.LockedPalette;
import com.joshuaberry.palettegadgets.palette.SavedPalettes;
import com.joshuaberry.palettegadgets.palette.SelectedBlock;
import com.joshuaberry.palettegadgets.palette.WeightedEntry;
import com.joshuaberry.palettegadgets.palette.WeightedPicker;
import com.joshuaberry.palettegadgets.placement.CopiedBlocks;
import com.joshuaberry.palettegadgets.placement.FoundBlock;
import com.joshuaberry.palettegadgets.registry.ModDataComponents;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentUtils;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/**
 * A powered, ranged tool that uses blocks from the player's inventory. Handles everything the tools share: aiming,
 * power, choosing blocks and settings. Subclasses decide which positions to use and what to do there.
 *
 * <p>In random mode it mixes the blocks in the hotbar. Otherwise it uses the one block picked with shift + right-click.
 *
 * <p>Normally the odds follow the hotbar, so they shift as stacks run down. Locking the pattern stores the current
 * ratio on the tool as a {@link LockedPalette}, which keeps it the same for a whole build. A locked tool takes
 * the blocks from anywhere the player carries them, using {@link FoundBlock}, so the hotbar is free for other things.
 */
public abstract class PaletteGadgetItem extends Item {
    /** Names of the key bindings. They are here, not in client code, so the tooltip can use them. */
    public static final String SETTINGS_KEY_NAME = "key.palettegadgets.open_settings";
    public static final String UNDO_KEY_NAME = "key.palettegadgets.undo";

    protected PaletteGadgetItem(Properties properties) {
        super(properties);
    }

    /** What the tool does at each position. */
    public abstract GadgetAction action(ItemStack tool);

    /**
     * The positions a click would change, in the order to do them. Also called on the client every tick to draw the
     * outlines, so it must not change anything.
     */
    public abstract List<BlockPos> findTargets(Level level, Player player, InteractionHand hand, ItemStack tool, BlockHitResult hit);

    /** How many ticks to spread a click over, given how many blocks it changes. 1 does everything at once. */
    protected int ticksFor(ItemStack tool, int blocks) {
        return action(tool).ticksFor(blocks);
    }

    /** Called when there was nothing to do. */
    protected void onNoTargets(Player player, ItemStack tool) {}

    /** Whether right-clicking only works when aiming at something. */
    protected boolean needsTarget() {
        return true;
    }

    /** Whether to refuse a click if the player doesn't have the blocks and power for all of it. */
    protected boolean mustFinish() {
        return false;
    }

    /** The most blocks one click may change. */
    protected int maxBlocks() {
        return Integer.MAX_VALUE;
    }

    /** Explains why a click can't work, or returns empty if it can. Checked before looking for targets. */
    protected Optional<Component> findProblem(Level level, Player player, ItemStack tool, BlockHitResult clicked) {
        return Optional.empty();
    }

    /** Sneak + right-click on a block. Returns whether it did something. */
    protected boolean onSneakClick(ServerLevel level, Player player, ItemStack tool, BlockHitResult hit) {
        return selectBlock(level, player, tool, hit);
    }

    /** Explains how to pick a block. */
    public Component pickHint() {
        return Component.translatable("tooltip.palettegadgets.select");
    }

    /** Adds the tooltip lines only this tool has. */
    protected void addDetails(ItemStack tool, List<Component> lines) {}

    /** Lets a subclass change what counts as clicked, before anything in the world is changed. */
    protected BlockHitResult adjustHit(Level level, Player player, InteractionHand hand, ItemStack tool, BlockHitResult hit) {
        return hit;
    }

    /** Finds the block, or fluid if the tool is set to that, the player is looking at, up to the tool's range. */
    public static BlockHitResult aim(Player player, ItemStack tool) {
        Vec3 eyes = player.getEyePosition();
        double range = Math.max(Config.toolRange(), player.blockInteractionRange());
        return player.level().clip(new ClipContext(eyes, eyes.add(player.getLookAngle().scale(range)),
                ClipContext.Block.OUTLINE, GadgetSettings.of(tool).fluids() ? ClipContext.Fluid.ANY : ClipContext.Fluid.NONE, player));
    }

    /** What a click would change right now. Used for the outlines. */
    public List<BlockPos> previewTargets(Player player, InteractionHand hand, ItemStack tool) {
        BlockHitResult hit = aim(player, tool);
        if (hit.getType() == HitResult.Type.MISS) {
            return List.of();
        }
        return player.isSecondaryUseActive()
                ? List.of(hit.getBlockPos()) // the block that would be picked
                : findTargets(player.level(), player, hand, tool, adjustHit(player.level(), player, hand, tool, hit));
    }

    /** Called on both client and server when right-clicking a block within normal reach. */
    @Override
    public InteractionResult useOn(UseOnContext context) {
        Player player = context.getPlayer();
        if (player == null) {
            return InteractionResult.FAIL; // e.g. used by a machine; there is no hotbar to read
        }
        // The client stops here: it only swings the arm. The server changes the blocks and tells the client.
        if (!(context.getLevel() instanceof ServerLevel level)) {
            return InteractionResult.SUCCESS;
        }
        BlockHitResult hit = new BlockHitResult(
                context.getClickLocation(), context.getClickedFace(), context.getClickedPos(), context.isInside());
        // Minecraft's own aiming goes straight through fluids, so aim again. Not in adventure mode, where Minecraft has only
        // checked that this exact block may be changed.
        if (GadgetSettings.of(context.getItemInHand()).fluids() && player.getAbilities().mayBuild) {
            BlockHitResult aimed = aim(player, context.getItemInHand());
            hit = aimed.getType() == HitResult.Type.MISS ? hit : aimed;
        }
        // Returning FAIL rather than PASS also stops the game from calling use() below for the same click.
        return act(level, player, context.getHand(), context.getItemInHand(), hit) ? InteractionResult.CONSUME : InteractionResult.FAIL;
    }

    /** Called on both sides when no block is within normal reach. This is what makes the tool work at range. */
    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack tool = player.getItemInHand(hand);
        BlockHitResult hit = aim(player, tool);
        // Minecraft checks for adventure mode before useOn, but not before use.
        boolean missed = hit.getType() == HitResult.Type.MISS && (needsTarget() || player.isSecondaryUseActive());
        if (missed || !player.getAbilities().mayBuild) {
            return InteractionResultHolder.pass(tool);
        }
        if (!(level instanceof ServerLevel serverLevel)) {
            return InteractionResultHolder.success(tool);
        }
        return act(serverLevel, player, hand, tool, hit) ? InteractionResultHolder.consume(tool) : InteractionResultHolder.fail(tool);
    }

    private boolean act(ServerLevel level, Player player, InteractionHand hand, ItemStack tool, BlockHitResult clicked) {
        if (player.isSecondaryUseActive()) { // sneaking
            return onSneakClick(level, player, tool, clicked);
        }
        if (GadgetRun.isBusy(player)) {
            return false; // still working on the previous click
        }
        Optional<Component> problem = findProblem(level, player, tool, clicked);
        if (problem.isPresent()) {
            player.displayClientMessage(problem.get(), true);
            return false;
        }
        BlockHitResult hit = adjustHit(level, player, hand, tool, clicked);
        // Find all the positions before changing any, because changes affect what matches.
        List<BlockPos> targets = findTargets(level, player, hand, tool, hit);
        if (targets.isEmpty()) {
            onNoTargets(player, tool);
            return false;
        }

        BlockPlan plan = plan(player, hand, tool, hit, targets);
        Optional<Component> shortage = findShortage(player, tool, targets, plan);
        if (shortage.isPresent()) {
            player.displayClientMessage(shortage.get(), true);
            return false;
        }
        return GadgetRun.start(level, player, hand, this, hit, targets, plan);
    }

    /**
     * Chooses the blocks before starting. Gives the same answer on the client and the server, which is what lets the client
     * show them beforehand.
     */
    BlockPlan plan(Player player, InteractionHand hand, ItemStack tool, BlockHitResult hit, List<BlockPos> targets) {
        if (mustFinish()) {
            return BlockPlan.forAll(player, tool, targets);
        }
        GadgetAction action = action(tool);
        return BlockPlan.untilOut(player, tool, targets, (pos, block) ->
                action.stateAfter(player.level(), player, hand, stackOf(block), hit, pos).isPresent());
    }

    /** Whether it uses the hotbar's mix or a picked block. If not, those settings do nothing. */
    public boolean mixesBlocks() {
        return true;
    }

    /** What a click would leave at each of these targets. Positions that wouldn't change are left out. */
    public Map<BlockPos, BlockState> previewBlocks(Player player, InteractionHand hand, ItemStack tool, List<BlockPos> targets) {
        BlockHitResult hit = adjustHit(player.level(), player, hand, tool, aim(player, tool));
        return previewBlocks(player, hand, tool, plan(player, hand, tool, hit, targets));
    }

    /** The same, for a plan that has already been made. */
    public Map<BlockPos, BlockState> previewBlocks(Player player, InteractionHand hand, ItemStack tool, BlockPlan plan) {
        if (!plan.states().isEmpty()) {
            Map<BlockPos, BlockState> copied = new HashMap<>(plan.states());
            plan.states().forEach((pos, state) -> {
                if (CopiedBlocks.isTwoHigh(state)) {
                    copied.put(pos.above(), CopiedBlocks.withWaterAt(CopiedBlocks.upperHalf(state), player.level(), pos.above()));
                }
            });
            return copied;
        }
        BlockHitResult hit = adjustHit(player.level(), player, hand, tool, aim(player, tool));
        GadgetAction action = action(tool);
        Map<ResourceLocation, ItemStack> stacks = new HashMap<>();
        Map<BlockPos, BlockState> states = new HashMap<>();
        plan.blocks().forEach((pos, block) -> action.stateAfter(player.level(), player, hand,
                stacks.computeIfAbsent(block, PaletteGadgetItem::stackOf), hit, pos).ifPresent(state -> states.put(pos, state)));
        return states;
    }

    private static ItemStack stackOf(ResourceLocation block) {
        return new ItemStack(BuiltInRegistries.ITEM.get(block)); // air if its mod was removed
    }

    /** Makes the next random mix a different one. */
    static void reroll(ItemStack tool, RandomSource random) {
        tool.set(ModDataComponents.NEXT_ROLL, random.nextInt());
    }

    /** Saves the hotbar's current mix under a name, replacing any palette that has it. Works on every tool. Server only. */
    public static void savePalette(Player player, ItemStack tool, String name) {
        String cleaned = SavedPalettes.cleanName(name);
        LockedPalette palette = LockedPalette.capture(player.getInventory());
        if (cleaned.isEmpty() || palette.entries().isEmpty()) {
            player.displayClientMessage(Component.translatable(cleaned.isEmpty()
                    ? "message.palettegadgets.palette.no_name" : "message.palettegadgets.no_blocks"), true);
            return;
        }
        Optional<SavedPalettes> saved = tool.getOrDefault(ModDataComponents.SAVED_PALETTES, SavedPalettes.EMPTY).with(cleaned, palette);
        if (saved.isEmpty()) {
            player.displayClientMessage(Component.translatable("message.palettegadgets.palette.full", SavedPalettes.MAX_PALETTES), true);
            return;
        }
        tool.set(ModDataComponents.SAVED_PALETTES, saved.get());
        ((PaletteGadgetItem) tool.getItem()).onPaletteSaved(tool, saved.get(), cleaned);
        player.displayClientMessage(Component.translatable("message.palettegadgets.palette.saved", cleaned,
                ComponentUtils.formatList(palette.describe(), Component.literal(", "))), true);
    }

    /** Does nothing if there is no such palette. Server only. */
    public static void deletePalette(ItemStack tool, String name) {
        tool.set(ModDataComponents.SAVED_PALETTES, tool.getOrDefault(ModDataComponents.SAVED_PALETTES, SavedPalettes.EMPTY).without(name));
    }

    /** Called after a palette was saved on this tool. */
    protected void onPaletteSaved(ItemStack tool, SavedPalettes saved, String name) {}

    /** Explains why the player can't change all of these, if this tool minds. */
    final Optional<Component> findShortage(Player player, ItemStack tool, List<BlockPos> targets, BlockPlan plan) {
        if (targets.size() > maxBlocks()) {
            return Optional.of(Component.translatable("message.palettegadgets.too_big",
                    String.format("%,d", targets.size()), String.format("%,d", maxBlocks())));
        }
        return mustFinish() ? plan.findShortage(player, tool, targets) : Optional.empty();
    }

    /** Picks the block the player is looking at. For tools that use sneak + right-click for something else. */
    public static void selectAimedBlock(Player player, ItemStack tool) {
        BlockHitResult hit = aim(player, tool);
        if (hit.getType() != HitResult.Type.MISS) {
            selectBlock(player.level(), player, tool, hit);
        }
    }

    /** Makes the clicked block the one to use, and turns random mode off. */
    private static boolean selectBlock(Level level, Player player, ItemStack tool, BlockHitResult hit) {
        Optional<ResourceLocation> block = SelectedBlock.fromWorld(level, player, hit);
        if (block.isEmpty()) {
            player.displayClientMessage(Component.translatable("message.palettegadgets.cannot_select"), true);
            return false;
        }
        tool.set(ModDataComponents.SELECTED_BLOCK, block.get());
        tool.set(ModDataComponents.RANDOM, false);
        player.displayClientMessage(Component.translatable("message.palettegadgets.selected", LockedPalette.nameOf(block.get())), true);
        return true;
    }

    /** The blocks this tool can take from anywhere the player carries them, instead of only from the hotbar. */
    public Set<ResourceLocation> blocksFromAnywhere(ItemStack tool) {
        if (!GadgetSettings.of(tool).random()) {
            ResourceLocation selected = tool.get(ModDataComponents.SELECTED_BLOCK);
            return selected == null ? Set.of() : Set.of(selected);
        }
        LockedPalette locked = tool.get(ModDataComponents.LOCKED_PALETTE);
        return locked == null ? Set.of() : locked.blocks();
    }

    /** Picks the block to use at a position that has no planned one, or returns empty if the tool can't continue. */
    static Optional<FoundBlock> pickBlock(Player player, ItemStack tool, BlockPos pos) {
        if (!GadgetSettings.of(tool).random()) {
            return Optional.ofNullable(tool.get(ModDataComponents.SELECTED_BLOCK))
                    .flatMap(block -> FoundBlock.anywhere(player, block));
        }
        LockedPalette locked = tool.get(ModDataComponents.LOCKED_PALETTE);
        if (locked == null) {
            return pickRandom(HotbarPalette.read(player.getInventory()), stack -> LockedPalette.idOf(stack).toString(), tool, pos)
                    .map(FoundBlock::inInventory);
        }
        return pickRandom(locked.entries(), ResourceLocation::toString, tool, pos).flatMap(block -> findPlanned(player, tool, block));
    }

    /** Finds a planned block: in the hotbar, or anywhere if the pattern is locked. */
    static Optional<FoundBlock> findPlanned(Player player, ItemStack tool, ResourceLocation block) {
        LockedPalette locked = tool.get(ModDataComponents.LOCKED_PALETTE);
        if (locked == null) {
            return LockedPalette.findInHotbar(player.getInventory(), block).map(FoundBlock::inInventory);
        }
        // Stop as soon as any block is missing, even if this pick wouldn't have needed it. Carrying on with the others
        // would slowly skew the pattern.
        return locked.firstMissing(player).isPresent() ? Optional.empty() : FoundBlock.anywhere(player, block);
    }

    /** Always the same for the same tool and position, until the tool is rerolled. */
    static <T> Optional<T> pickRandom(List<WeightedEntry<T>> entries, Function<T, String> nameOf, ItemStack tool, BlockPos pos) {
        Clumping clumping = GadgetSettings.of(tool).clumping();
        // SplittableRandom scrambles its seed well, so neighbouring positions get unrelated numbers. The big number, an arbitrary
        // odd one, keeps two rolls from giving the same pattern moved over by a few blocks.
        long seed = pos.asLong() + tool.getOrDefault(ModDataComponents.NEXT_ROLL, 0) * 0xC2B2AE3D27D4EB4FL;
        return clumping == Clumping.OFF
                ? WeightedPicker.pick(entries, new SplittableRandom(seed)::nextInt)
                : ClumpedPicker.pick(entries, nameOf, pos, clumping.scale());
    }

    static void explainNoBlock(Player player, ItemStack tool) {
        if (!GadgetSettings.of(tool).random()) {
            ResourceLocation selected = tool.get(ModDataComponents.SELECTED_BLOCK);
            player.displayClientMessage(selected == null
                    ? ((PaletteGadgetItem) tool.getItem()).pickHint()
                    : Component.translatable("message.palettegadgets.out_of", LockedPalette.nameOf(selected)), true);
            return;
        }
        LockedPalette locked = tool.get(ModDataComponents.LOCKED_PALETTE);
        Optional<ResourceLocation> missing = locked == null ? Optional.empty() : locked.firstMissing(player);
        player.displayClientMessage(missing
                .map(block -> Component.translatable("message.palettegadgets.missing", LockedPalette.nameOf(block)))
                .orElseGet(() -> Component.translatable("message.palettegadgets.no_blocks")), true);
    }

    /** Applies choices made in the settings menu. Server only. */
    public static void applySettings(Player player, ItemStack tool, GadgetSettings settings) {
        tool.set(ModDataComponents.AREA, settings.area());
        tool.set(ModDataComponents.FUZZY, settings.fuzzy());
        tool.set(ModDataComponents.CONNECTED, settings.connected());
        tool.set(ModDataComponents.RANDOM, settings.random());
        tool.set(ModDataComponents.CLUMPING, settings.clumping());
        tool.set(ModDataComponents.FLUIDS, settings.fluids());
        if (tool.getItem() instanceof RingGadgetItem) {
            tool.set(ModDataComponents.RING, settings.ring());
        } else if (tool.getItem() instanceof PolarArrayGadgetItem) {
            tool.set(ModDataComponents.ARRAY, settings.array());
        } else if (tool.getItem() instanceof GradientGadgetItem) {
            tool.set(ModDataComponents.GRADIENT, settings.gradient());
        }
        if (!settings.locked()) {
            tool.remove(ModDataComponents.LOCKED_PALETTE);
        } else if (!tool.has(ModDataComponents.LOCKED_PALETTE)) {
            lockPattern(player, tool);
        }
    }

    /** Locks the pattern to the hotbar's current ratio. */
    private static void lockPattern(Player player, ItemStack tool) {
        LockedPalette palette = LockedPalette.capture(player.getInventory());
        if (palette.entries().isEmpty()) {
            player.displayClientMessage(Component.translatable("message.palettegadgets.no_blocks"), true);
            return;
        }
        tool.set(ModDataComponents.LOCKED_PALETTE, palette);
        Component blocks = ComponentUtils.formatList(palette.describe(), Component.literal(", "));
        player.displayClientMessage(Component.translatable("message.palettegadgets.locked", blocks), true);
    }

    // Only the client shows tooltips, but this method exists on both sides and uses no client-only classes, so it is
    // safe here. Anything from net.minecraft.client must stay out of this class or a dedicated server will crash.
    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flag) {
        lines.add(powerText(stack).copy().withStyle(ChatFormatting.AQUA));
        ResourceLocation selected = stack.get(ModDataComponents.SELECTED_BLOCK);
        if (selected != null && mixesBlocks() && !GadgetSettings.of(stack).random()) {
            lines.add(Component.translatable("tooltip.palettegadgets.selected", LockedPalette.nameOf(selected)).withStyle(ChatFormatting.GOLD));
        }
        if (mixesBlocks()) {
            lines.add(Component.translatable("tooltip.palettegadgets.clumping", GadgetSettings.of(stack).clumping().displayName())
                    .withStyle(ChatFormatting.GRAY));
        }
        addDetails(stack, lines);
        lines.add(pickHint().copy().withStyle(ChatFormatting.GRAY));
        // Component.keybind shows whichever key the player has set.
        lines.add(Component.translatable("tooltip.palettegadgets.settings", Component.keybind(SETTINGS_KEY_NAME))
                .withStyle(ChatFormatting.GRAY));
        lines.add(Component.translatable("tooltip.palettegadgets.undo", Component.keybind(UNDO_KEY_NAME))
                .withStyle(ChatFormatting.GRAY));
    }

    public static Component powerText(ItemStack tool) {
        return Component.translatable("tooltip.palettegadgets.power",
                String.format("%,d", GadgetEnergy.get(tool)), String.format("%,d", Config.toolCapacity()));
    }

    // The bar under the item, normally used for durability, shows the charge.
    @Override
    public boolean isBarVisible(ItemStack stack) {
        return true;
    }

    @Override
    public int getBarWidth(ItemStack stack) {
        return Math.round(13F * GadgetEnergy.get(stack) / Config.toolCapacity()); // 13 pixels is a full bar
    }

    @Override
    public int getBarColor(ItemStack stack) {
        return Mth.color(0.9F, 0.2F, 0.2F);
    }

    /** NeoForge: without this, the tool would bob in the player's hand on every use, because its charge changes. */
    @Override
    public boolean shouldCauseReequipAnimation(ItemStack oldStack, ItemStack newStack, boolean slotChanged) {
        return slotChanged || !oldStack.is(newStack.getItem());
    }
}
