package io.github.term4.polyp.api.event.projectile;

import io.github.term4.polyp.mechanics.projectile.entities.FishingBobberEntity;
import io.github.term4.polyp.world.MechanicsWorld;
import io.github.term4.polyp.world.WorldEvent;
import net.minestom.server.coordinate.Vec;
import net.minestom.server.entity.Entity;
import net.minestom.server.event.trait.CancellableEvent;
import net.minestom.server.event.trait.EntityInstanceEvent;
import org.jetbrains.annotations.NotNull;

/** A reeled-in rod is about to pull {@link #getEntity()} toward the angler; cancel to leave it be. */
public final class RodPullEvent implements WorldEvent, EntityInstanceEvent, CancellableEvent {

    private final FishingBobberEntity bobber;
    private final Entity hooked;
    private Vec pull;
    private boolean cancelled;

    public RodPullEvent(FishingBobberEntity bobber, Entity hooked, Vec pull) {
        this.bobber = bobber;
        this.hooked = hooked;
        this.pull = pull;
    }

    public FishingBobberEntity bobber() { return bobber; }
    /** Blocks per tick, added to the hooked body's motion. */
    public Vec pull() { return pull; }
    public void pull(Vec pull) { this.pull = pull; }

    @Override public @NotNull Entity getEntity() { return hooked; }
    @Override public boolean isCancelled() { return cancelled; }
    @Override public void setCancelled(boolean cancel) { this.cancelled = cancel; }
    @Override public MechanicsWorld world() { return MechanicsWorld.of(bobber); }
}
