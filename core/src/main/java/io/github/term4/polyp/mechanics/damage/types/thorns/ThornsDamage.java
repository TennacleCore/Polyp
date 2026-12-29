package io.github.term4.polyp.mechanics.damage.types.thorns;

import io.github.term4.polyp.mechanics.damage.types.DamageType;
import io.github.term4.polyp.mechanics.damage.types.DamageTypeConfig;
import io.github.term4.polyp.mechanics.damage.types.VanillaTypes;
import net.kyori.adventure.key.Key;

/** Armor still applies, both eras. */
public final class ThornsDamage extends DamageType {

    public static final Key KEY = Key.key("minecraft:thorns");
    public static final ThornsDamage INSTANCE = new ThornsDamage();

    private ThornsDamage() {
        super(KEY, "Thorns", VanillaTypes.THORNS, DamageTypeConfig.builder(KEY).baseAmount(0.0).build());
    }
}
