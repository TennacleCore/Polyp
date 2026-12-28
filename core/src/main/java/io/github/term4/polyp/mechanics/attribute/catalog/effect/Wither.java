package io.github.term4.polyp.mechanics.attribute.catalog.effect;

import io.github.term4.polyp.mechanics.damage.types.wither.WitherDamage;
import net.kyori.adventure.key.Key;

/** Identical in 1.8 and 26. */
public final class Wither {

    public static final Key KEY = Key.key("minecraft:wither");

    private Wither() {}

    public static final DamageOverTime INSTANCE = DamageOverTime.builder(KEY)
            .type(WitherDamage.INSTANCE)
            .interval(DamageOverTime.halving(40))
            .amount(1.0)
            .build();
}
