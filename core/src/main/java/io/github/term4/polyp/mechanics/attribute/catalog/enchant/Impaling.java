package io.github.term4.polyp.mechanics.attribute.catalog.enchant;

import io.github.term4.polyp.mechanics.attribute.Attribute;
import io.github.term4.polyp.mechanics.attribute.AttributeConfigResolver.AttributeContext;
import io.github.term4.polyp.mechanics.attribute.combat.CombatFacts;
import io.github.term4.polyp.mechanics.attribute.combat.MonsterTypes;
import io.github.term4.polyp.mechanics.attribute.source.ItemSource;
import io.github.term4.polyp.mechanics.attribute.source.Source;
import net.kyori.adventure.key.Key;
import net.minestom.server.entity.Entity;
import net.minestom.server.entity.attribute.AttributeOperation;

import java.util.List;

/** {@code 2.5 × level} against {@code #sensitive_to_impaling}; modern only. A thrown trident reads {@link #bonus}. */
public final class Impaling {

    public static final Key KEY = Key.key("minecraft:impaling");
    private static final double PER_LEVEL = 2.5;

    private Impaling() {}

    public static double bonus(int level, Entity target) {
        return level > 0 && MonsterTypes.sensitiveToImpaling(target) ? PER_LEVEL * level : 0;
    }

    public static final Source INSTANCE = new ItemSource(KEY) {
        @Override public List<Mod> modifiers(int level, AttributeContext ctx) {
            double add = bonus(level, ctx.fact(CombatFacts.TARGET));
            return add == 0 ? List.of() : List.of(new Mod(Attribute.MELEE_FLAT_ADD, AttributeOperation.ADD_VALUE, add));
        }
    };
}
