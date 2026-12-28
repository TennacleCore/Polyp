package io.github.term4.polyp.mechanics.damage.types.projectile;

import io.github.term4.polyp.mechanics.attribute.defense.ProtectionCategory;
import io.github.term4.polyp.mechanics.damage.types.DamageType;
import io.github.term4.polyp.mechanics.damage.types.DamageTypeConfig;
import io.github.term4.polyp.mechanics.damage.types.VanillaTypes;
import net.kyori.adventure.key.Key;

import java.util.Set;

public final class TridentDamage extends DamageType {

    public static final Key KEY = Key.key("minecraft:trident");
    public static final TridentDamage INSTANCE = new TridentDamage();

    private TridentDamage() {
        super(KEY, "Trident", VanillaTypes.TRIDENT, DamageTypeConfig.builder(KEY).baseAmount(0.0).build());
    }

    @Override public Set<ProtectionCategory> protectionCategories() { return Set.of(ProtectionCategory.PROJECTILE); }
}
