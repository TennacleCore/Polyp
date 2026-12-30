package io.github.term4.polyp.mechanics.damage.types.fall;

import io.github.term4.polyp.mechanics.attribute.defense.ProtectionCategory;
import io.github.term4.polyp.mechanics.damage.types.DamageType;
import io.github.term4.polyp.mechanics.damage.types.VanillaTypes;
import net.kyori.adventure.key.Key;

import java.util.Set;

/** A fall onto an upright dripstone tip ({@code minecraft:stalagmite}); {@link FallDamage} deals it where a {@link Landing} names it. */
public final class StalagmiteDamage extends DamageType {

    public static final Key KEY = Key.key("minecraft:stalagmite");
    public static final StalagmiteDamage INSTANCE = new StalagmiteDamage();

    private StalagmiteDamage() {
        super(KEY, "Stalagmite", VanillaTypes.STALAGMITE, FallDamageConfig.builder().key(KEY).build());
    }

    @Override public Set<ProtectionCategory> protectionCategories() { return Set.of(ProtectionCategory.FALL); }
}
