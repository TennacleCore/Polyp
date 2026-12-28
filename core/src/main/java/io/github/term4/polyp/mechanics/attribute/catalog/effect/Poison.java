package io.github.term4.polyp.mechanics.attribute.catalog.effect;

import io.github.term4.polyp.mechanics.damage.types.magic.MagicDamage;
import net.kyori.adventure.key.Key;

/** Identical in 1.8 and 26. */
public final class Poison {

    public static final Key KEY = Key.key("minecraft:poison");

    private Poison() {}

    public static final DamageOverTime INSTANCE = DamageOverTime.builder(KEY)
            .type(MagicDamage.INSTANCE)
            .interval(DamageOverTime.halving(25))
            .amount(1.0)
            .spareAtOrBelow(1f)
            .build();
}
