package io.github.term4.polyp.mechanics.attribute.catalog.enchant;

import io.github.term4.polyp.mechanics.attribute.Attribute;
import io.github.term4.polyp.mechanics.attribute.AttributeConfigResolver.AttributeContext;
import io.github.term4.polyp.mechanics.attribute.catalog.effect.Slowness;
import io.github.term4.polyp.mechanics.attribute.source.ItemSource;
import io.github.term4.polyp.mechanics.attribute.source.Source;
import io.github.term4.polyp.mechanics.attribute.combat.CombatFacts;
import io.github.term4.polyp.mechanics.attribute.combat.HitContext;
import io.github.term4.polyp.mechanics.attribute.combat.MonsterTypes;
import io.github.term4.polyp.mechanics.attribute.combat.OnHit;
import net.kyori.adventure.key.Key;
import net.minestom.server.entity.Entity;
import net.minestom.server.entity.attribute.AttributeOperation;
import net.minestom.server.potion.Potion;
import net.minestom.server.potion.PotionEffect;

import java.util.List;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.IntToDoubleFunction;
import java.util.function.IntUnaryOperator;

/**
 * Bane of Arthropods - {@code 2.5 × level} melee bonus vs arthropods (like {@link Smite}, gated on the combat
 * {@link CombatFacts#TARGET target}), plus {@code 20 + rand(10×level)} ticks of Slowness IV as an {@link OnHit} effect.
 * The slowness needs {@link Slowness} registered to
 * move the victim.
 */
public final class Bane {

    public static final Key KEY = Key.key("minecraft:bane_of_arthropods");
    private Bane() {}

    // 1.8 EnchantmentWeaponDamage.a; Slowness IV
    public static final Source INSTANCE = of(level -> 2.5 * level,
            level -> 20 + ThreadLocalRandom.current().nextInt(10 * level), 3);

    public static Source of(IntToDoubleFunction bonus, IntUnaryOperator slownessTicks, int slownessAmplifier) {
        return new BaneSource(bonus, slownessTicks, slownessAmplifier);
    }

    private static final class BaneSource extends ItemSource implements OnHit {
        private final IntToDoubleFunction bonus;
        private final IntUnaryOperator slownessTicks;
        private final int slownessAmplifier;

        private BaneSource(IntToDoubleFunction bonus, IntUnaryOperator slownessTicks, int slownessAmplifier) {
            super(KEY);
            this.bonus = bonus;
            this.slownessTicks = slownessTicks;
            this.slownessAmplifier = slownessAmplifier;
        }

        @Override public List<Mod> modifiers(int level, AttributeContext ctx) {
            Entity target = ctx.fact(CombatFacts.TARGET);
            if (level <= 0 || !MonsterTypes.isArthropod(target)) return List.of();
            return List.of(new Mod(Attribute.MELEE_FLAT_ADD, AttributeOperation.ADD_VALUE, bonus.applyAsDouble(level)));
        }

        @Override public void onHit(HitContext ctx) {
            if (ctx.level() <= 0 || !MonsterTypes.isArthropod(ctx.victim())) return;
            int ticks = slownessTicks.applyAsInt(ctx.level());
            if (ticks <= 0) return;
            // flags 0 would hide the swirl + icon vanilla shows
            ctx.victim().addEffect(new Potion(PotionEffect.SLOWNESS, (byte) slownessAmplifier, ticks,
                    (byte) (Potion.PARTICLES_FLAG | Potion.ICON_FLAG)));
        }
    }
}
