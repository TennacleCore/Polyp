package io.github.term4.polyp.mechanics.attribute.catalog.enchant;

import io.github.term4.polyp.mechanics.attribute.source.ItemSource;
import io.github.term4.polyp.mechanics.attribute.source.Source;
import io.github.term4.polyp.mechanics.experience.XpRepair;
import net.kyori.adventure.key.Key;

import java.util.List;
import java.util.function.IntBinaryOperator;

/** Mending (26 only): picked-up experience mends a worn or held item at 2 durability a point. */
public final class Mending {

    public static final Key KEY = Key.key("minecraft:mending");
    public static final Source INSTANCE = of((xp, level) -> xp * 2);

    private Mending() {}

    /** {@code durability}: (xp, level) to durability bought. */
    public static Source of(IntBinaryOperator durability) {
        return new MendingSource(durability);
    }

    private static final class MendingSource extends ItemSource implements XpRepair {
        private final IntBinaryOperator durability;

        private MendingSource(IntBinaryOperator durability) {
            super(KEY);
            this.durability = durability;
        }

        @Override public List<Mod> modifiers(int level) { return List.of(); }
        @Override public int durability(int xp, int level) { return durability.applyAsInt(xp, level); }
    }
}
