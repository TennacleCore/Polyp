package io.github.term4.polyp.mechanics.damage;

import net.minestom.server.entity.Entity;

/**
 * A self-driven environmental damage scan, run by {@link EnvironmentalDamageTicker} once per instance tick against each
 * living, non-exempt entity and each {@link Hurtable}. The dispatcher already filtered out dead/creative/spectator/flying
 * entities, so a producer only does its own contact test and emits.
 */
@FunctionalInterface
public interface EnvironmentalTickProducer {

    void tick(Entity entity, DamageSystem system);

    /** Also runs for creative and flying bodies; never for the dead or a {@code SpectatorMode} one. */
    default boolean reachesExempt() { return false; }
}
