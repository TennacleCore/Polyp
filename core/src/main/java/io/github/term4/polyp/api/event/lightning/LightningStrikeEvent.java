package io.github.term4.polyp.api.event.lightning;

import io.github.term4.polyp.mechanics.lightning.LightningBolt;
import io.github.term4.polyp.world.MechanicsWorld;
import io.github.term4.polyp.world.WorldEvent;
import net.minestom.server.coordinate.Pos;
import net.minestom.server.event.trait.CancellableEvent;

/** Before a bolt enters the world; cancel to call nothing down. */
public final class LightningStrikeEvent implements WorldEvent, CancellableEvent {

    private final LightningBolt bolt;
    private final MechanicsWorld world;
    private final Pos position;
    private boolean cancelled;

    public LightningStrikeEvent(LightningBolt bolt, MechanicsWorld world, Pos position) {
        this.bolt = bolt;
        this.world = world;
        this.position = position;
    }

    public LightningBolt bolt() { return bolt; }
    public Pos position() { return position; }

    @Override public MechanicsWorld world() { return world; }
    @Override public boolean isCancelled() { return cancelled; }
    @Override public void setCancelled(boolean cancel) { this.cancelled = cancel; }
}
