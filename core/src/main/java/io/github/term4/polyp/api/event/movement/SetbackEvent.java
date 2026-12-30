package io.github.term4.polyp.api.event.movement;

import io.github.term4.polyp.world.MechanicsWorld;
import io.github.term4.polyp.world.WorldEvent;
import net.minestom.server.coordinate.BlockVec;
import net.minestom.server.coordinate.Pos;
import net.minestom.server.entity.Player;
import net.minestom.server.event.trait.CancellableEvent;
import net.minestom.server.event.trait.PlayerInstanceEvent;
import org.jetbrains.annotations.NotNull;

/** {@code restrictMovement} is about to pull a player back out of {@link #block()}; cancel to let the move stand. */
public final class SetbackEvent implements WorldEvent, PlayerInstanceEvent, CancellableEvent {

    private final Player player;
    private final Pos from;
    private final Pos to;
    private final BlockVec block;
    private Pos back;
    private boolean cancelled;

    public SetbackEvent(@NotNull Player player, @NotNull Pos from, @NotNull Pos to, @NotNull BlockVec block, @NotNull Pos back) {
        this.player = player;
        this.from = from;
        this.to = to;
        this.block = block;
        this.back = back;
    }

    public @NotNull Pos from() { return from; }
    public @NotNull Pos to() { return to; }
    public @NotNull BlockVec block() { return block; }

    /** Where the player is put; the view stays {@link #to()}'s. */
    public @NotNull Pos back() { return back; }
    public void back(@NotNull Pos back) { this.back = back; }

    @Override public @NotNull Player getPlayer() { return player; }
    @Override public boolean isCancelled() { return cancelled; }
    @Override public void setCancelled(boolean cancel) { this.cancelled = cancel; }
    @Override public MechanicsWorld world() { return MechanicsWorld.of(player); }
}
