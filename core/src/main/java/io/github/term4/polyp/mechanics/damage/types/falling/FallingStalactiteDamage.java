package io.github.term4.polyp.mechanics.damage.types.falling;

import io.github.term4.polyp.entity.FallingBlockEntity;
import io.github.term4.polyp.mechanics.damage.types.DamageType;
import io.github.term4.polyp.mechanics.damage.types.VanillaTypes;
import net.kyori.adventure.key.Key;

/** A falling dripstone tip's landing ({@code minecraft:falling_stalactite}), dealt by {@link FallingBlockEntity}. */
public final class FallingStalactiteDamage extends DamageType {

    public static final Key KEY = Key.key("minecraft:falling_stalactite");
    public static final FallingStalactiteDamage INSTANCE = new FallingStalactiteDamage();

    private FallingStalactiteDamage() {
        super(KEY, "Falling stalactite", VanillaTypes.FALLING_STALACTITE, FallingBlockConfig.builder().key(KEY).build());
    }
}
