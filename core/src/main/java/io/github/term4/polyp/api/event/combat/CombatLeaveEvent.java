package io.github.term4.polyp.api.event.combat;

import io.github.term4.polyp.world.MechanicsWorld;
import io.github.term4.polyp.world.WorldEvent;
import net.minestom.server.entity.Player;
import net.minestom.server.event.trait.PlayerEvent;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/** A player went unhit long enough, died, or changed worlds. Not fired for a disconnect: {@code combat().inCombat} still answers there. */
public final class CombatLeaveEvent implements WorldEvent, PlayerEvent {

    private final Player player;
    private final long ticks;
    private final boolean died;

    public CombatLeaveEvent(@NotNull Player player, long ticks, boolean died) {
        this.player = player;
        this.ticks = ticks;
        this.died = died;
    }

    /** How long combat lasted. */
    public long ticks() { return ticks; }

    /** Also for a death a game decided by cancelling {@code FatalDamageEvent}. */
    public boolean died() { return died; }

    @Override public @NotNull Player getPlayer() { return player; }
    @Override public @Nullable MechanicsWorld world() { return MechanicsWorld.find(player); }
}
