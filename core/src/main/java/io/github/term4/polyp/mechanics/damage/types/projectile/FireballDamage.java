package io.github.term4.polyp.mechanics.damage.types.projectile;

import io.github.term4.polyp.mechanics.attribute.defense.ProtectionCategory;
import io.github.term4.polyp.mechanics.damage.types.DamageType;
import io.github.term4.polyp.mechanics.damage.types.DamageTypeConfig;
import io.github.term4.polyp.mechanics.damage.types.VanillaTypes;
import net.kyori.adventure.key.Key;

import java.util.Set;

/**
 * A fireball's direct hit ({@code minecraft:fireball}); the amount is the fireball type's {@code damage}. 1.8
 * {@code DamageSource.fireball} is a projectile and a fire source: armor applies, Projectile and Fire Protection both
 * count, and Fire Resistance refuses it.
 */
public final class FireballDamage extends DamageType {

    public static final Key KEY = Key.key("minecraft:fireball");
    public static final FireballDamage INSTANCE = new FireballDamage();

    private FireballDamage() {
        super(KEY, "Fireball", VanillaTypes.FIREBALL, DamageTypeConfig.builder(KEY).baseAmount(0.0).build());
    }

    @Override public Set<ProtectionCategory> protectionCategories() {
        return Set.of(ProtectionCategory.PROJECTILE, ProtectionCategory.FIRE);
    }
}
