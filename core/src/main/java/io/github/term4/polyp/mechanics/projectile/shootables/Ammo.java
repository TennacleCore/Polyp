package io.github.term4.polyp.mechanics.projectile.shootables;

import net.minestom.server.entity.Player;
import net.minestom.server.entity.PlayerHand;
import net.minestom.server.item.ItemStack;
import org.jetbrains.annotations.Nullable;

import java.util.function.Predicate;

/** {@code Player.getProjectile}: a held round first (off hand, then main), then the inventory in slot order. */
public final class Ammo {

    private Ammo() {}

    /** {@code hand} set = held, else {@code slot}. */
    public record Found(ItemStack stack, @Nullable PlayerHand hand, int slot) {
        public void consume(Player player, int count) {
            ItemStack rest = stack.withAmount(stack.amount() - count);
            if (hand != null) player.setItemInHand(hand, rest);
            else player.getInventory().setItemStack(slot, rest);
        }
    }

    public static @Nullable Found find(Player player, Predicate<ItemStack> fires) {
        for (PlayerHand hand : new PlayerHand[]{PlayerHand.OFF, PlayerHand.MAIN}) {
            ItemStack held = player.getItemInHand(hand);
            if (!held.isAir() && fires.test(held)) return new Found(held, hand, -1);
        }
        var inv = player.getInventory();
        for (int i = 0; i < inv.getSize(); i++) {
            ItemStack stack = inv.getItemStack(i);
            if (!stack.isAir() && fires.test(stack)) return new Found(stack, null, i);
        }
        return null;
    }
}
