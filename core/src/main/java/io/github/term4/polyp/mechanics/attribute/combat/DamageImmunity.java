package io.github.term4.polyp.mechanics.attribute.combat;

import net.kyori.adventure.key.Key;

/** An armor enchant that refuses damage types outright (26 {@code damage_immunity}): no flash, no i-frames. */
public interface DamageImmunity {

    boolean immuneTo(Key damageType);
}
