package io.github.term4.polyp.mechanics.attribute.source;

import io.github.term4.polyp.Services;
import net.minestom.server.entity.Entity;
import net.minestom.server.entity.LivingEntity;
import io.github.term4.polyp.mechanics.damage.DamageSnapshot;

/**
 * Generic lifecycle hooks a {@link Source} runs while active on an entity. Domain-agnostic - domain dispatch (e.g. combat
 * on-hit) layers on top in the owning system.
 */
public interface Behavior {

    Behavior NONE = new Behavior() {};

    default void onApply(Entity entity, int level) {}

    default void onRemove(Entity entity, int level) {}

    /** Re-applied while already active. Default = vanilla's combine pair; override for custom stacking. */
    default void onRefresh(Entity entity, int oldLevel, int newLevel) {
        onRemove(entity, oldLevel);
        onApply(entity, newLevel);
    }

    /** Applied, but a stronger or longer one stays active over it. */
    default void onCovered(Entity entity, int level) {}

    /** The one over it ended. */
    default void onUncovered(Entity entity, int oldLevel, int newLevel) { onRefresh(entity, oldLevel, newLevel); }

    /** Ticks between {@link #onTick} calls; {@code 0} = never. */
    default int tickInterval(int level) { return 0; }

    default void onTick(Entity entity, int level) {}

    /** {@link #onTick} with the service hub, for behaviors that consume other systems. */
    default void onTick(Services services, Entity entity, int level) { onTick(entity, level); }

    /** {@code onMobRemoved} by {@code KILLED}: at the death, before the effects clear. */
    default void onDeath(Services services, LivingEntity entity, int level) {}

    /** {@code onMobHurt}: a hit that was not fully blocked. */
    default void onHurt(Services services, LivingEntity entity, int level, DamageSnapshot hit, float dealt) {}
}
