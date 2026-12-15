package io.github.term4.polyp.api.event.knockback;

import org.jetbrains.annotations.NotNull;
import net.minestom.server.event.trait.EntityEvent;
import io.github.term4.polyp.world.WorldEvent;
import io.github.term4.polyp.world.MechanicsWorld;
import io.github.term4.polyp.Services;
import io.github.term4.polyp.mechanics.knockback.KnockbackSnapshot;
import net.minestom.server.coordinate.Vec;
import net.minestom.server.entity.Entity;
import org.jetbrains.annotations.Nullable;

/**
 * Fired after a knockback's velocity has been applied to the target - informational. The post-knockback counterpart to
 * {@link PreKnockbackEvent} / {@link KnockbackEvent}.
 */
public final class KnockbackAppliedEvent implements WorldEvent, EntityEvent {

    private final KnockbackSnapshot snapshot;
    private final Services services;
    private final Vec velocity;

    public KnockbackAppliedEvent(KnockbackSnapshot snapshot, Vec velocity, Services services) {
        this.snapshot = snapshot;
        this.services = services;
        this.velocity = velocity;
    }

    public KnockbackSnapshot snapshot() { return snapshot; }

    public Services services() { return services; }

    /** Velocity actually applied (post-quantize when on). */
    public Vec velocity() { return velocity; }

    public @Nullable Entity source() { return snapshot.source(); }
    public @Nullable Entity target() { return snapshot.target(); }
    /** The victim's gameplay world. */
    public @Nullable MechanicsWorld world() { return target() != null ? MechanicsWorld.find(target()) : null; }

    @Override public @NotNull Entity getEntity() { return snapshot().target(); }
}
