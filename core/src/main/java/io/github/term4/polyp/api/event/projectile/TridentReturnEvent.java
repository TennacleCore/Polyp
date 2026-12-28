package io.github.term4.polyp.api.event.projectile;

import io.github.term4.polyp.mechanics.projectile.entities.arrow.TridentEntity;
import io.github.term4.polyp.world.MechanicsWorld;
import io.github.term4.polyp.world.WorldEvent;
import net.minestom.server.entity.Entity;
import net.minestom.server.event.trait.CancellableEvent;
import net.minestom.server.event.trait.EntityInstanceEvent;
import org.jetbrains.annotations.NotNull;

/** A Loyalty trident is about to start home to {@link #owner()}; cancel and it stays where it is for good. */
public final class TridentReturnEvent implements WorldEvent, EntityInstanceEvent, CancellableEvent {

    private final TridentEntity trident;
    private final Entity owner;
    private boolean cancelled;

    public TridentReturnEvent(TridentEntity trident, Entity owner) {
        this.trident = trident;
        this.owner = owner;
    }

    public Entity owner() { return owner; }

    @Override public @NotNull TridentEntity getEntity() { return trident; }
    @Override public boolean isCancelled() { return cancelled; }
    @Override public void setCancelled(boolean cancel) { this.cancelled = cancel; }
    @Override public MechanicsWorld world() { return MechanicsWorld.of(trident); }
}
