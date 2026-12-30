package io.github.term4.polyp.api.event.hunger;

import io.github.term4.polyp.mechanics.hunger.HungerSystem;
import io.github.term4.polyp.world.MechanicsWorld;
import io.github.term4.polyp.world.WorldEvent;
import net.kyori.adventure.key.Key;
import net.minestom.server.entity.Player;
import net.minestom.server.event.trait.CancellableEvent;
import net.minestom.server.event.trait.PlayerInstanceEvent;
import org.jetbrains.annotations.NotNull;

/** A player is about to gain {@link #amount()} exhaustion, scope rules applied. Movement charges it many times a second. */
public final class ExhaustionEvent implements WorldEvent, PlayerInstanceEvent, CancellableEvent {

    private final Player player;
    private final Key source;
    private float amount;
    private boolean cancelled;

    public ExhaustionEvent(@NotNull Player player, @NotNull Key source, float amount) {
        this.player = player;
        this.source = source;
        this.amount = amount;
    }

    /** What charged it: a {@link HungerSystem} {@code _COST} key, or an app's own. */
    public @NotNull Key source() { return source; }

    public float amount() { return amount; }
    public void amount(float amount) { this.amount = amount; }

    @Override public @NotNull Player getPlayer() { return player; }
    @Override public boolean isCancelled() { return cancelled; }
    @Override public void setCancelled(boolean cancel) { this.cancelled = cancel; }
    @Override public MechanicsWorld world() { return MechanicsWorld.of(player); }
}
