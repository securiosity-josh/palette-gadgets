package com.joshuaberry.palettegadgets.client;

import java.util.List;

import com.joshuaberry.palettegadgets.item.GadgetAction;
import com.joshuaberry.palettegadgets.item.PaletteGadgetItem;

import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;

/** Outlines the blocks a held tool would change. Without it you couldn't tell what you are aiming at from far away. */
final class TargetOutline {
    private static List<BlockPos> targets = List.of();
    private static boolean exchanging;

    private TargetOutline() {}

    /** Works out the targets once per tick rather than per frame, as big areas take some work. */
    static void tick(LocalPlayer player) {
        targets = List.of();
        if (player == null || player.isSpectator()) {
            return;
        }
        for (InteractionHand hand : InteractionHand.values()) {
            ItemStack stack = player.getItemInHand(hand);
            if (stack.getItem() instanceof PaletteGadgetItem tool) {
                targets = tool.previewTargets(player, hand, stack);
                exchanging = tool.action(stack) == GadgetAction.EXCHANGE;
                return;
            }
        }
    }

    static List<BlockPos> targets() {
        return targets;
    }

    static void render(RenderLevelStageEvent.AfterTranslucentParticles event) {
        if (targets.isEmpty()) {
            return;
        }
        Lines.draw(event, (pose, lines) -> {
            for (BlockPos pos : targets) {
                // Slightly larger than the block, so the lines don't flicker against its faces.
                Lines.box(pose.last(), lines, new AABB(pos).inflate(0.003), exchanging ? Lines.EXCHANGE : Lines.PLACE);
            }
        });
    }
}
