package io.github.term4.polyp.mechanics.damage.types.falling;

import io.github.term4.polyp.entity.FallingBlockEntity;
import io.github.term4.polyp.mechanics.damage.types.DamageType;
import io.github.term4.polyp.mechanics.damage.types.VanillaTypes;
import net.kyori.adventure.key.Key;

/** A falling anvil's landing ({@code minecraft:falling_anvil}), dealt by {@link FallingBlockEntity}. */
public final class FallingAnvilDamage extends DamageType {

    public static final Key KEY = Key.key("minecraft:falling_anvil");
    public static final FallingAnvilDamage INSTANCE = new FallingAnvilDamage();

    private FallingAnvilDamage() {
        super(KEY, "Falling anvil", VanillaTypes.FALLING_ANVIL, FallingBlockConfig.builder().key(KEY).build());
    }
}
