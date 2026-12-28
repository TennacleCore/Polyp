package io.github.term4.polyp.api.event.lightning;

import io.github.term4.polyp.mechanics.lightning.LightningBolt;
import io.github.term4.polyp.world.MechanicsWorld;
import io.github.term4.polyp.world.WorldEvent;
import net.minestom.server.entity.Entity;
import net.minestom.server.event.trait.CancellableEvent;
import net.minestom.server.event.trait.EntityInstanceEvent;
import org.jetbrains.annotations.NotNull;

/** A bolt is about to burn and hurt {@link #getEntity()}, once per live tick it touches it; cancel to spare it. */
public final class LightningHitEvent implements WorldEvent, EntityInstanceEvent, CancellableEvent {

    private final LightningBolt bolt;
    private final Entity target;
    private float damage;
    private int fireTicks;
    private boolean cancelled;

    public LightningHitEvent(LightningBolt bolt, Entity target, float damage, int fireTicks) {
        this.bolt = bolt;
        this.target = target;
        this.damage = damage;
        this.fireTicks = fireTicks;
    }

    public LightningBolt bolt() { return bolt; }
    public float damage() { return damage; }
    public void damage(float damage) { this.damage = damage; }
    /** Burn for a body not already burning; 0 sets nothing alight. */
    public int fireTicks() { return fireTicks; }
    public void fireTicks(int fireTicks) { this.fireTicks = fireTicks; }

    @Override public @NotNull Entity getEntity() { return target; }
    @Override public boolean isCancelled() { return cancelled; }
    @Override public void setCancelled(boolean cancel) { this.cancelled = cancel; }
    @Override public MechanicsWorld world() { return MechanicsWorld.of(bolt); }
}
