package io.github.term4.polyp.api.event.block;

import io.github.term4.polyp.world.MechanicsWorld;
import io.github.term4.polyp.world.WorldEvent;
import net.minestom.server.coordinate.Point;
import net.minestom.server.entity.Player;
import net.minestom.server.event.trait.CancellableEvent;
import net.minestom.server.event.trait.PlayerInstanceEvent;
import org.jetbrains.annotations.NotNull;

/**
 * A charged respawn anchor was used where anchors work, which in vanilla sets the player's spawn there. Polyp keeps no
 * spawns: setting it, and spending a charge on the respawn, is the app's own respawn logic. Cancel when nothing was set
 * (vanilla stays silent for the spawn already held).
 */
public final class RespawnAnchorSpawnEvent implements WorldEvent, PlayerInstanceEvent, CancellableEvent {

    private final Player player;
    private final MechanicsWorld world;
    private final Point anchor;
    private final int charges;
    private boolean cancelled;

    public RespawnAnchorSpawnEvent(Player player, MechanicsWorld world, Point anchor, int charges) {
        this.player = player;
        this.world = world;
        this.anchor = anchor;
        this.charges = charges;
    }

    @Override public @NotNull Player getPlayer() { return player; }
    @Override public MechanicsWorld world() { return world; }
    public Point anchor() { return anchor; }
    public int charges() { return charges; }

    @Override public boolean isCancelled() { return cancelled; }
    @Override public void setCancelled(boolean cancel) { this.cancelled = cancel; }
}
