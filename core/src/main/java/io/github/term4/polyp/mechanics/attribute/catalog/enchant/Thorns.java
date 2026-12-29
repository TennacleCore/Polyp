package io.github.term4.polyp.mechanics.attribute.catalog.enchant;

import io.github.term4.polyp.Services;
import io.github.term4.polyp.fx.Fx;
import io.github.term4.polyp.fx.FxContext;
import io.github.term4.polyp.item.Enchants;
import io.github.term4.polyp.mechanics.attribute.combat.HurtContext;
import io.github.term4.polyp.mechanics.attribute.combat.OnHurt;
import io.github.term4.polyp.mechanics.attribute.source.ArmorSource;
import io.github.term4.polyp.mechanics.attribute.source.Source;
import io.github.term4.polyp.mechanics.damage.DamageSnapshot;
import io.github.term4.polyp.mechanics.damage.DamageSystem;
import io.github.term4.polyp.mechanics.damage.DamageSystem.DamageOutcome;
import io.github.term4.polyp.mechanics.damage.types.thorns.ThornsDamage;
import io.github.term4.polyp.mechanics.durability.DurabilitySystem;
import io.github.term4.polyp.mechanics.knockback.KnockbackSnapshot;
import io.github.term4.polyp.world.WorldPolicy;
import net.kyori.adventure.key.Key;
import net.minestom.server.entity.Entity;
import net.minestom.server.entity.EquipmentSlot;
import net.minestom.server.entity.LivingEntity;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.IntToDoubleFunction;
import java.util.random.RandomGenerator;

/** Thorns: each worn piece rolls on its own level when its wearer takes a landed attack. */
public final class Thorns {

    public static final Key KEY = Key.key("minecraft:thorns");

    /** 1.8 {@code EnchantmentThorns.onUserHurt}. */
    public static final Source LEGACY = of(level -> 0.15 * level,
            (level, random) -> level > 10 ? level - 10 : 1 + random.nextInt(4), new Wear(3, 1, true));
    /** 26 {@code thorns.json}. */
    public static final Source MODERN = of(level -> 0.15 * level,
            (level, random) -> 1 + random.nextFloat() * 4, new Wear(2, 0, false));

    private Thorns() {}

    @FunctionalInterface
    public interface Roll {
        float damage(int level, RandomGenerator random);
    }

    /** {@code firstPiece}: the first thorns piece from the boots up wears (1.8 {@code getEnchantedItem}), not the roller. */
    public record Wear(int proc, int miss, boolean firstPiece) {}

    public static Source of(IntToDoubleFunction chance, Roll damage, Wear wear) {
        return new ThornsSource(chance, damage, wear);
    }

    private static final class ThornsSource extends ArmorSource implements OnHurt {
        private final IntToDoubleFunction chance;
        private final Roll damage;
        private final Wear wear;

        private ThornsSource(IntToDoubleFunction chance, Roll damage, Wear wear) {
            super(KEY);
            this.chance = chance;
            this.damage = damage;
            this.wear = wear;
        }

        @Override public List<Mod> modifiers(int level) { return List.of(); }

        @Override public void onHurt(HurtContext ctx) {
            int level = ctx.level();
            if (level <= 0) return;
            RandomGenerator random = ThreadLocalRandom.current();
            boolean proc = random.nextFloat() < chance.applyAsDouble(level);
            if (proc) hurt(ctx, damage.damage(level, random));
            int amount = proc ? wear.proc() : wear.miss();
            DurabilitySystem durability = ctx.services().durability();
            EquipmentSlot slot = wear.firstPiece() ? firstPiece(ctx.victim()) : ctx.slot();
            if (amount > 0 && durability != null && slot != null) durability.damage(ctx.victim(), slot, amount);
        }

        private static void hurt(HurtContext ctx, float amount) {
            Services s = ctx.services();
            LivingEntity victim = ctx.victim();
            Entity attacker = ctx.attacker();
            if (!WorldPolicy.canAffect(victim, attacker)) return;
            DamageSystem damage = s.damage();
            if (damage != null) {
                DamageSnapshot snap = DamageSnapshot.of(attacker, ThornsDamage.INSTANCE).withSource(victim).withAmount(amount);
                damage.land(snap, () -> {
                    DamageOutcome outcome = damage.apply(snap);
                    if (outcome == DamageOutcome.FRESH_DAMAGE && s.knockback() != null) {
                        s.knockback().apply(new KnockbackSnapshot(attacker, false, victim, victim.getPosition(), null, null));
                    }
                    return outcome;
                });
            }
            Fx.play(s, Fx.THORNS, FxContext.of(attacker));
        }

        private static @Nullable EquipmentSlot firstPiece(LivingEntity wearer) {
            for (EquipmentSlot slot : FEET_FIRST) {
                if (Enchants.level(wearer.getEquipment(slot), KEY) > 0) return slot;
            }
            return null;
        }
    }

    private static final EquipmentSlot[] FEET_FIRST = {
            EquipmentSlot.BOOTS, EquipmentSlot.LEGGINGS, EquipmentSlot.CHESTPLATE, EquipmentSlot.HELMET};
}
