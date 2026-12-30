package io.github.term4.polyp.api.event.consume;

import io.github.term4.polyp.world.MechanicsWorld;
import io.github.term4.polyp.world.WorldEvent;
import net.minestom.server.coordinate.Pos;
import net.minestom.server.entity.LivingEntity;
import net.minestom.server.event.trait.CancellableEvent;
import net.minestom.server.event.trait.EntityInstanceEvent;
import org.jetbrains.annotations.NotNull;

/** A chorus fruit found its landing spot. Cancelled, nobody moves and no other spot is tried; the item is still eaten. */
public final class RandomTeleportEvent implements WorldEvent, EntityInstanceEvent, CancellableEvent {

    private final LivingEntity entity;
    private final Pos from;
    private Pos target;
    private boolean cancelled;

    public RandomTeleportEvent(@NotNull LivingEntity entity, @NotNull Pos from, @NotNull Pos target) {
        this.entity = entity;
        this.from = from;
        this.target = target;
    }

    public @NotNull Pos from() { return from; }

    public @NotNull Pos target() { return target; }
    /** Used as given: not checked for floor or space. */
    public void target(@NotNull Pos target) { this.target = target; }

    @Override public @NotNull LivingEntity getEntity() { return entity; }
    @Override public boolean isCancelled() { return cancelled; }
    @Override public void setCancelled(boolean cancel) { this.cancelled = cancel; }
    @Override public MechanicsWorld world() { return MechanicsWorld.of(entity); }
}
