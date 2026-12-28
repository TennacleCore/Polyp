package io.github.term4.polyp.mechanics.damage.types.wither;

import io.github.term4.polyp.mechanics.damage.types.DamageType;
import io.github.term4.polyp.mechanics.damage.types.DamageTypeConfig;
import io.github.term4.polyp.mechanics.damage.types.VanillaTypes;
import net.kyori.adventure.key.Key;

/** {@code minecraft:wither}: armor-bypassing in 1.8 and 26. */
public final class WitherDamage extends DamageType {

    public static final Key KEY = Key.key("minecraft:wither");
    public static final WitherDamage INSTANCE = new WitherDamage();

    private WitherDamage() {
        super(KEY, "Wither", VanillaTypes.WITHER,
                DamageTypeConfig.builder(KEY).baseAmount(0.0).bypassArmor(true).build());
    }
}
