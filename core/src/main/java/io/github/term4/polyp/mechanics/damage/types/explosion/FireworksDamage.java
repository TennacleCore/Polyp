package io.github.term4.polyp.mechanics.damage.types.explosion;

import io.github.term4.polyp.mechanics.attribute.defense.ProtectionCategory;
import io.github.term4.polyp.mechanics.damage.types.DamageType;
import io.github.term4.polyp.mechanics.damage.types.DamageTypeConfig;
import io.github.term4.polyp.mechanics.damage.types.VanillaTypes;
import net.kyori.adventure.key.Key;

import java.util.Set;

/** {@code minecraft:fireworks}: tagged is_explosion, so Blast Protection takes it; unlike explosion it knocks back. */
public final class FireworksDamage extends DamageType {

    public static final Key KEY = Key.key("minecraft:fireworks");
    public static final FireworksDamage INSTANCE = new FireworksDamage();

    private FireworksDamage() {
        super(KEY, "Fireworks", VanillaTypes.FIREWORKS, DamageTypeConfig.builder(KEY).baseAmount(0.0).build());
    }

    @Override public Set<ProtectionCategory> protectionCategories() { return Set.of(ProtectionCategory.EXPLOSION); }
}
