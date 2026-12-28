package io.github.term4.polyp.mechanics.lightning;

import net.minestom.server.entity.Entity;

import java.util.concurrent.ThreadLocalRandom;

/** Code on top of a {@link LightningConfig}: each hook defaults to vanilla. */
public interface LightningBehavior {

    LightningBehavior VANILLA = new LightningBehavior() {};

    /** Re-strikes after the first, each a fresh two ticks of hits and a fire at the strike point. */
    default int flashes(LightningBolt bolt) { return ThreadLocalRandom.current().nextInt(3) + 1; }

    default boolean affects(LightningBolt bolt, Entity target) { return true; }

    /** Once, on the bolt's first tick. */
    default void onStrike(LightningBolt bolt) {}

    /** After the config's fire and damage. */
    default void onHit(LightningBolt bolt, Entity target) {}
}
