package io.github.term4.polyp.util;

import io.github.term4.polyp.platform.player.PolypPlayer;
import net.minestom.server.entity.GameMode;
import net.minestom.server.entity.Player;
import net.minestom.server.entity.PlayerHand;
import net.minestom.server.item.ItemStack;
import net.minestom.server.utils.inventory.PlayerInventoryUtils;
import net.minestom.server.component.DataComponents;
import net.minestom.server.event.EventDispatcher;
import net.minestom.server.event.player.PlayerHandAnimationEvent;
import net.minestom.server.item.component.SwingAnimation;
import net.minestom.server.network.packet.server.play.SwingAnimationPacket;

/** Held-item helpers shared by the use-item paths. */
public final class HeldItems {

    private HeldItems() {}

    /** Shrinks the held stack by one outside creative (the vanilla use-consume). */
    public static void consumeOne(Player player, PlayerHand hand) {
        if (player.getGameMode() == GameMode.CREATIVE) return;
        ItemStack held = player.getItemInHand(hand);
        player.setItemInHand(hand, held.withAmount(held.amount() - 1));
    }

    /** {@code stopUsingItem}: the hand goes down on every screen, the player's own included. */
    public static void stopUsing(Player player) {
        PlayerHand hand = player.getItemUseHand();
        if (hand == null) return;
        player.refreshActiveHand(false, hand == PlayerHand.OFF, false);
        player.clearItemUse();
    }

    /** Vanilla's server swing for a use, to viewers alone: a 26.3+ client predicts its own and sends nothing. */
    public static void useSwing(Player player, PlayerHand hand) {
        // an older client sends its own; PolypPlayer keeps that one and drops this
        SwingAnimation animation = player.getItemInHand(hand).get(DataComponents.INTERACT_ANIMATION, SwingAnimation.DEFAULT);
        EventDispatcher.callCancellable(new PlayerHandAnimationEvent(player, hand),
                () -> player.sendPacketToViewers(new SwingAnimationPacket(player.getEntityId(), hand, animation)));
    }

    /**
     * Sends the hand's stack again: every client spends a throwable itself (1.8 {@code ItemEgg.onItemRightClick},
     * 26.1 {@code ItemStack.consume}) before the server answers, so a use the server refused leaves it one short.
     */
    public static void resend(Player player, PlayerHand hand) {
        int slot = hand == PlayerHand.OFF ? PlayerInventoryUtils.OFFHAND_SLOT : player.getHeldSlot();
        if (player instanceof PolypPlayer op) op.inventorySync().resend(slot);
        else player.getInventory().update();
    }
}
