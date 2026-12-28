package io.github.term4.polyp.mechanics.damage.types.lightning;

import io.github.term4.polyp.mechanics.damage.types.DamageType;
import io.github.term4.polyp.mechanics.damage.types.DamageTypeConfig;
import io.github.term4.polyp.mechanics.damage.types.VanillaTypes;
import net.kyori.adventure.key.Key;

public final class LightningBoltDamage extends DamageType {

    public static final Key KEY = Key.key("minecraft:lightning_bolt");
    public static final LightningBoltDamage INSTANCE = new LightningBoltDamage();

    private LightningBoltDamage() {
        super(KEY, "Lightning", VanillaTypes.LIGHTNING_BOLT, DamageTypeConfig.builder(KEY).baseAmount(0.0).build());
    }
}
