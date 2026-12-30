package io.github.term4.polyp.mechanics.damage;

import io.github.term4.polyp.Services;

/** A non-living entity that takes hits itself (an end crystal); the damage pipeline hands it the hit whole. */
public interface Hurtable {

    /** Vanilla's {@code hurtServer}: whether the hit counted. */
    boolean hurt(DamageSnapshot snap, Services services);

    /** Vanilla {@code fireImmune}: never lit, and flame, lava and burning pass it by. */
    default boolean fireImmune() { return false; }
}
