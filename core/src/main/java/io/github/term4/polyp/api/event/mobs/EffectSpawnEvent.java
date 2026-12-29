package io.github.term4.polyp.api.event.mobs;

import io.github.term4.polyp.world.MechanicsWorld;
import io.github.term4.polyp.world.WorldEvent;
import net.minestom.server.coordinate.Pos;
import net.minestom.server.coordinate.Vec;
import net.minestom.server.entity.EntityType;
import net.minestom.server.entity.LivingEntity;
import net.minestom.server.event.trait.CancellableEvent;
import org.jetbrains.annotations.NotNull;

/**
 * A mob an effect calls for: Infested's silverfish, Oozing's slimes. Polyp spawns only the kinds it has (silverfish),
 * so an app that wants Oozing spawns its slimes here.
 */
public final class EffectSpawnEvent implements WorldEvent, CancellableEvent {

    private final MechanicsWorld world;
    private final LivingEntity host;
    private final EntityType type;
    private final Pos position;
    private final Vec velocity;
    private boolean cancelled;

    public EffectSpawnEvent(@NotNull MechanicsWorld world, @NotNull LivingEntity host, @NotNull EntityType type,
                            @NotNull Pos position, @NotNull Vec velocity) {
        this.world = world;
        this.host = host;
        this.type = type;
        this.position = position;
        this.velocity = velocity;
    }

    public @NotNull MechanicsWorld world() { return world; }
    /** The body carrying the effect. */
    public @NotNull LivingEntity host() { return host; }
    public @NotNull EntityType type() { return type; }
    public @NotNull Pos position() { return position; }
    /** Blocks per tick. */
    public @NotNull Vec velocity() { return velocity; }

    @Override public boolean isCancelled() { return cancelled; }
    @Override public void setCancelled(boolean cancel) { this.cancelled = cancel; }
}
