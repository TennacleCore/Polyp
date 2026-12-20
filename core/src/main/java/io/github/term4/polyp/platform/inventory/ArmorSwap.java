package io.github.term4.polyp.platform.inventory;

import io.github.term4.polyp.platform.player.PlayerConfig;
import io.github.term4.polyp.platform.player.PolypPlayer;
import net.minestom.server.component.DataComponents;
import net.minestom.server.event.EventDispatcher;
import net.minestom.server.event.player.PlayerUseItemEvent;
import net.minestom.server.item.ItemStack;
import net.minestom.server.item.component.Equippable;
import net.minestom.server.listener.PlayerPositionListener;
import net.minestom.server.network.packet.client.play.ClientUseItemPacket;
import net.minestom.server.network.packet.server.play.AcknowledgeBlockChangePacket;
import org.jetbrains.annotations.NotNull;

/** {@link PlayerConfig#armorSwap}: armor used from the hand onto a filled slot, where Minestom always swaps. */
final class ArmorSwap {

    private ArmorSwap() {}

    /** {@code true}: the use is done, without a swap. */
    static boolean refuses(@NotNull ClientUseItemPacket packet, @NotNull PolypPlayer player) {
        if (player.inventorySync().armorSwap()) return false;
        ItemStack held = player.getItemInHand(packet.hand());
        Equippable armor = held.get(DataComponents.EQUIPPABLE);
        if (armor == null || !armor.swappable() || armor.slot().armorSlot() <= 0) return false;
        if (player.getEquipment(armor.slot()).isAir()) return false;
        PlayerPositionListener.playerRotation(player, packet.yaw(), packet.pitch());
        EventDispatcher.call(new PlayerUseItemEvent(player, packet.hand(), held, 0));
        player.sendPacket(new AcknowledgeBlockChangePacket(packet.sequence()));
        player.inventorySync().swapPredicted(armor.slot().armorSlot());
        return true;
    }
}
