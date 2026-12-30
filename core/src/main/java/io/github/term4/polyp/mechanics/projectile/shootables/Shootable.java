package io.github.term4.polyp.mechanics.projectile.shootables;

import io.github.term4.polyp.mechanics.projectile.ProjectileSystem;
import net.minestom.server.event.Event;
import net.minestom.server.event.EventNode;
import org.jetbrains.annotations.NotNull;

/**
 * A pluggable launcher: an item that fires a projectile (bow, crossbow, rod), as opposed to a thrown item that is the
 * projectile (snowball/egg/pearl). Mounts its item listeners under the projectile node and launches via
 * {@link ProjectileSystem#launch}. A preset keeps one instance for good: each distinct one mounts once and stays.
 */
@FunctionalInterface
public interface Shootable {

    /** Mounts this launcher's listeners on {@code node}, which hears only the players whose scope lists it; work outside it asks {@link ProjectileSystem#carries}. */
    void install(@NotNull EventNode<@NotNull Event> node, @NotNull ProjectileSystem system);
}
