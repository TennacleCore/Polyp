package io.github.term4.polyp.mechanics.attribute.catalog.effect;

import io.github.term4.polyp.mechanics.attribute.source.Behavior;
import io.github.term4.polyp.mechanics.attribute.source.EntitySource;
import io.github.term4.polyp.mechanics.attribute.source.Source;
import net.kyori.adventure.key.Key;
import net.minestom.server.entity.Entity;
import net.minestom.server.entity.LivingEntity;
import io.github.term4.polyp.mechanics.attribute.Attribute;
import net.minestom.server.entity.attribute.AttributeOperation;

import java.util.List;

/** Health Boost - {@code +4 × level} max health; health over the new max is cut on expiry. Identical in 1.8 and 26. */
public final class HealthBoost {

    public static final Key KEY = Key.key("minecraft:health_boost");

    private HealthBoost() {}

    private static final Behavior CLAMP = new Behavior() {
        @Override public void onRemove(Entity entity, int level) {
            if (!(entity instanceof LivingEntity living)) return;
            float max = (float) living.getAttributeValue(net.minestom.server.entity.attribute.Attribute.MAX_HEALTH);
            if (living.getHealth() > max) living.setHealth(max);
        }
    };

    public static final Source INSTANCE = new EntitySource(KEY) {
        @Override public List<Mod> modifiers(int level) {
            return level <= 0 ? List.of() : List.of(new Mod(Attribute.MAX_HEALTH, AttributeOperation.ADD_VALUE, 4.0 * level));
        }
        @Override public Behavior behavior() { return CLAMP; }
    };
}
