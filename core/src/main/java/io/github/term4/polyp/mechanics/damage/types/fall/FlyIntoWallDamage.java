package io.github.term4.polyp.mechanics.damage.types.fall;

import io.github.term4.polyp.mechanics.damage.types.DamageType;
import io.github.term4.polyp.mechanics.damage.types.DamageTypeConfig;
import io.github.term4.polyp.mechanics.damage.types.VanillaTypes;
import net.kyori.adventure.key.Key;

public final class FlyIntoWallDamage extends DamageType {

    public static final Key KEY = Key.key("minecraft:fly_into_wall");
    public static final FlyIntoWallDamage INSTANCE = new FlyIntoWallDamage();

    private FlyIntoWallDamage() {
        super(KEY, "Fly into wall", VanillaTypes.FLY_INTO_WALL,
                DamageTypeConfig.builder(KEY).baseAmount(0.0).bypassArmor(true).build());
    }
}
