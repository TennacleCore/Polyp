package io.github.term4.polyp.mechanics.attribute.catalog.enchant;

import io.github.term4.polyp.mechanics.attribute.source.ItemSource;
import io.github.term4.polyp.mechanics.attribute.source.Source;
import io.github.term4.polyp.mechanics.attribute.combat.HitContext;
import io.github.term4.polyp.mechanics.attribute.combat.OnHit;
import io.github.term4.polyp.mechanics.damage.DamageSystem;
import io.github.term4.polyp.mechanics.damage.types.burning.Ignite;
import net.kyori.adventure.key.Key;

import java.util.List;
import java.util.function.IntUnaryOperator;

/**
 * Fire Aspect - {@code level × 4} seconds of fire on a melee hit ({@code EntityHuman.attack}, identical 1.8/26). An
 * {@link ItemSource} with no modifiers, pure {@link OnHit}; the burn itself is the existing {@code on_fire} damage type.
 */
public final class FireAspect {

    public static final Key KEY = Key.key("minecraft:fire_aspect");
    public static final Source INSTANCE = of(level -> level * 4 * 20);

    private FireAspect() {}

    public static Source of(IntUnaryOperator ticks) { return new FireAspectSource(ticks); }

    private static final class FireAspectSource extends ItemSource implements OnHit {
        private final IntUnaryOperator ticks;

        private FireAspectSource(IntUnaryOperator ticks) {
            super(KEY);
            this.ticks = ticks;
        }

        @Override public List<Mod> modifiers(int level) { return List.of(); }

        @Override public void onHit(HitContext ctx) {
            if (ctx.level() <= 0) return;
            Ignite.ignite(ctx.victim(), ticks.applyAsInt(ctx.level()), DamageSystem.KEY);
        }
    }
}
