package io.github.term4.polyp.mechanics.attribute.catalog.enchant;

import io.github.term4.polyp.mechanics.attribute.defense.ArmorConfig;
import io.github.term4.polyp.item.Enchants;
import net.kyori.adventure.key.Key;

import java.util.function.IntToDoubleFunction;

/** Breach - takes {@code 0.15 × level} off the fraction the victim's armor blocks; 26 only. */
public final class Breach {

    public static final Key KEY = Key.key("minecraft:breach");

    private Breach() {}

    public static final ArmorConfig.Effectiveness INSTANCE = of(level -> 0.15 * level);

    public static ArmorConfig.Effectiveness of(IntToDoubleFunction reduction) {
        return (weapon, victim, fraction) -> {
            int level = Enchants.level(weapon, KEY);
            return level > 0 ? fraction - (float) reduction.applyAsDouble(level) : fraction;
        };
    }
}
