package io.github.term4.polyp.mechanics.lightning;

import net.minestom.server.entity.Entity;

/** Code on top of a {@link LightningConfig}: each hook defaults to vanilla. */
public interface LightningBehavior {

    LightningBehavior VANILLA = new LightningBehavior() {};

    default boolean affects(LightningBolt bolt, Entity target) { return true; }

    /** Once, on the bolt's first tick. */
    default void onStrike(LightningBolt bolt) {}

    /** After the hit's fire and damage. */
    default void onHit(LightningBolt bolt, Entity target) {}
}
