package io.github.term4.polyp.mechanics.attribute.catalog.enchant;

import io.github.term4.polyp.mechanics.attribute.Attribute;
import io.github.term4.polyp.mechanics.attribute.source.HeldSource;
import io.github.term4.polyp.mechanics.attribute.source.Source;
import net.kyori.adventure.key.Key;
import net.minestom.server.entity.attribute.AttributeOperation;

import java.util.List;
import java.util.function.IntToDoubleFunction;

/** Sweeping Edge (26 only): {@code level / (level + 1)} on the holder's {@code SWEEPING_DAMAGE_RATIO}. */
public final class SweepingEdge {

    public static final Key KEY = Key.key("minecraft:sweeping_edge");

    private SweepingEdge() {}

    public static final Source INSTANCE = of(level -> level / (level + 1.0));

    public static Source of(IntToDoubleFunction amount) {
        return new HeldSource(KEY) {
            @Override public List<Mod> modifiers(int level) {
                return level <= 0 ? List.of()
                        : List.of(new Mod(Attribute.SWEEPING_DAMAGE_RATIO, AttributeOperation.ADD_VALUE, amount.applyAsDouble(level)));
            }
        };
    }
}
