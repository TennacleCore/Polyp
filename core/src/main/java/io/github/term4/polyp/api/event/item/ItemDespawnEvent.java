package io.github.term4.polyp.api.event.item;

import io.github.term4.polyp.entity.DroppedItemEntity;
import io.github.term4.polyp.world.MechanicsWorld;
import io.github.term4.polyp.world.WorldEvent;
import net.minestom.server.event.trait.CancellableEvent;
import net.minestom.server.event.trait.EntityInstanceEvent;
import org.jetbrains.annotations.NotNull;

/** An item's time ran out; cancel to start it over. Pickups, merges, damage and the void don't fire it. */
public final class ItemDespawnEvent implements WorldEvent, EntityInstanceEvent, CancellableEvent {

    private final DroppedItemEntity item;
    private boolean cancelled;

    public ItemDespawnEvent(@NotNull DroppedItemEntity item) {
        this.item = item;
    }

    public @NotNull DroppedItemEntity item() { return item; }

    @Override public @NotNull DroppedItemEntity getEntity() { return item; }
    @Override public boolean isCancelled() { return cancelled; }
    @Override public void setCancelled(boolean cancel) { this.cancelled = cancel; }
    @Override public MechanicsWorld world() { return MechanicsWorld.of(item); }
}
