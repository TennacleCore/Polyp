package io.github.term4.polyp.api.event.projectile;

import io.github.term4.polyp.world.MechanicsWorld;
import io.github.term4.polyp.world.WorldEvent;
import net.minestom.server.entity.Player;
import net.minestom.server.entity.PlayerHand;
import net.minestom.server.event.trait.CancellableEvent;
import net.minestom.server.event.trait.PlayerInstanceEvent;
import net.minestom.server.item.ItemStack;
import org.jetbrains.annotations.NotNull;

import java.util.List;

/** A full charge is about to load {@link #rounds()} into the crossbow; cancel and it stays empty. */
public final class CrossbowLoadEvent implements WorldEvent, PlayerInstanceEvent, CancellableEvent {

    private final Player player;
    private final PlayerHand hand;
    private final ItemStack crossbow;
    private final List<ItemStack> rounds;
    private boolean consume;
    private boolean cancelled;

    public CrossbowLoadEvent(Player player, PlayerHand hand, ItemStack crossbow, List<ItemStack> rounds, boolean consume) {
        this.player = player;
        this.hand = hand;
        this.crossbow = crossbow;
        this.rounds = rounds;
        this.consume = consume;
    }

    public PlayerHand hand() { return hand; }
    public ItemStack crossbow() { return crossbow; }
    /** Fired first; edit in place. */
    public List<ItemStack> rounds() { return rounds; }
    /** Whether one ammo item is taken from the player. */
    public boolean consume() { return consume; }
    public void consume(boolean consume) { this.consume = consume; }

    @Override public @NotNull Player getPlayer() { return player; }
    @Override public boolean isCancelled() { return cancelled; }
    @Override public void setCancelled(boolean cancel) { this.cancelled = cancel; }
    @Override public MechanicsWorld world() { return MechanicsWorld.find(player); }
}
