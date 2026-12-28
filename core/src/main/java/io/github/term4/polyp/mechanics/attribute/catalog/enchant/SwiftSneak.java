package io.github.term4.polyp.mechanics.attribute.catalog.enchant;

import io.github.term4.polyp.mechanics.attribute.Attribute;
import io.github.term4.polyp.mechanics.attribute.source.ArmorSource;
import io.github.term4.polyp.mechanics.attribute.source.Source;
import net.kyori.adventure.key.Key;
import net.minestom.server.entity.attribute.AttributeOperation;

import java.util.List;
import java.util.function.IntToDoubleFunction;

/** Swift Sneak (26 only): {@code +0.15 x level} on the wearer's {@code SNEAKING_SPEED}, which the client moves by. */
public final class SwiftSneak {

    public static final Key KEY = Key.key("minecraft:swift_sneak");

    private SwiftSneak() {}

    public static final Source INSTANCE = of(level -> 0.15 * level);

    public static Source of(IntToDoubleFunction amount) {
        return new ArmorSource(KEY) {
            @Override public List<Mod> modifiers(int level) {
                return level <= 0 ? List.of()
                        : List.of(new Mod(Attribute.SNEAKING_SPEED, AttributeOperation.ADD_VALUE, amount.applyAsDouble(level)));
            }
        };
    }
}
