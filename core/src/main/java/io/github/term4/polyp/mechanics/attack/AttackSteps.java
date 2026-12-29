package io.github.term4.polyp.mechanics.attack;

import io.github.term4.polyp.Services;
import io.github.term4.polyp.api.event.attack.AttackEvent;
import io.github.term4.polyp.fx.Fx;
import io.github.term4.polyp.fx.FxContext;
import io.github.term4.polyp.item.Enchants;
import io.github.term4.polyp.mechanics.attribute.catalog.enchant.Knockback;
import io.github.term4.polyp.mechanics.damage.DamageSnapshot;
import io.github.term4.polyp.mechanics.damage.DamageSystem;
import io.github.term4.polyp.mechanics.damage.DamageSystem.DamageOutcome;
import io.github.term4.polyp.mechanics.damage.types.melee.MeleeDamage;
import io.github.term4.polyp.mechanics.knockback.KnockbackConfig;
import io.github.term4.polyp.mechanics.knockback.KnockbackSnapshot;
import io.github.term4.polyp.mechanics.knockback.KnockbackSystem;
import io.github.term4.polyp.platform.player.PolypPlayer;
import io.github.term4.polyp.tracking.motion.MotionTracker;
import net.minestom.server.coordinate.Pos;
import net.minestom.server.entity.Entity;
import net.minestom.server.entity.LivingEntity;
import net.minestom.server.entity.attribute.Attribute;
import net.minestom.server.item.ItemStack;
import net.minestom.server.registry.RegistryKey;
import net.minestom.server.entity.damage.DamageType;
import org.jetbrains.annotations.Nullable;

/** The pieces both eras' melee rulesets are built from. */
public final class AttackSteps {

    private AttackSteps() {}

    /** Freezes the crit and the item, then runs {@code land} inside the damage system's hold for the victim. */
    public static void hold(AttackEvent event, Services services, Runnable land) {
        // crit runs a collision probe and item reads the hand: the hit reads both twice
        event.overrideCritical(event.critical());
        event.overrideItem(event.item());
        DamageSystem dmg = services.damage();
        if (dmg == null || event.target() == null) {
            land.run();
            return;
        }
        DamageSnapshot hit = DamageSnapshot.of(event.target(), MeleeDamage.INSTANCE)
                .withSource(event.attacker()).withItem(event.item());
        dmg.land(hit, () -> {
            land.run();
            return null;
        });
    }

    /** The melee damage at the event's charge; {@code FRESH_DAMAGE} with no damage system, as nothing absorbs it. */
    public static DamageOutcome damage(AttackEvent event, Services services) {
        return damage(event, services, 0f);
    }

    public static DamageOutcome damage(AttackEvent event, Services services, float itemBonus) {
        return damage(event, services, itemBonus, null);
    }

    public static DamageOutcome damage(AttackEvent event, Services services, float itemBonus, @Nullable Float base) {
        return damage(event, services, itemBonus, base, null);
    }

    /** {@code vanillaType}: in place of the item's own, as a mace smash. */
    public static DamageOutcome damage(AttackEvent event, Services services, float itemBonus, @Nullable Float base,
                                       @Nullable RegistryKey<DamageType> vanillaType) {
        DamageSystem dmg = services.damage();
        if (dmg == null || event.target() == null) return DamageOutcome.FRESH_DAMAGE;
        DamageSnapshot snap = MeleeDamage.INSTANCE.snapshot(
                event.attacker(), event.target(), event.critical(), event.item(), services, event.strength(), itemBonus, base);
        return dmg.apply(vanillaType != null ? snap.withVanillaType(vanillaType) : snap);
    }

    /** The crit and enchantment sparkles, each on its own. */
    public static void sparkles(AttackEvent event, Services services, boolean magic) {
        if (event.target() == null || services.damage() == null) return;
        boolean fake = event.finalSnap().aim() != null;
        FxContext fx = FxContext.of(event.attacker(), event.target());
        if (event.critical()) Fx.play(services, fake ? Fx.FAKE_CRIT : Fx.CRIT, fx);
        if (magic) Fx.play(services, fake ? Fx.FAKE_MAGIC_CRIT : Fx.MAGIC_CRIT, fx);
    }

    /** Whether the hit carries enchantment damage at all. */
    public static boolean magic(AttackEvent event, Services services) {
        return event.target() != null && MeleeDamage.enchantCritical(event.attacker(), event.target(), event.item(), services);
    }

    /** {@code getKnockback} before the sprint: the attacker's {@code attack_knockback} plus the weapon's Knockback level. */
    public static double knockbackLevel(@Nullable Entity attacker, @Nullable ItemStack item) {
        double attribute = attacker instanceof LivingEntity living
                ? living.getAttributeValue(Attribute.ATTACK_KNOCKBACK) : 0.0;
        return attribute + Enchants.level(item, Knockback.KEY);
    }

    /** The victim's knockback at {@code extraLevel}; {@code config} null = the victim's scoped one. */
    public static void knockback(AttackEvent event, Services services, double extraLevel, @Nullable KnockbackConfig config) {
        if (event.target() != null) knockback(event, event.target(), services, extraLevel, config);
    }

    public static void knockback(AttackEvent event, Entity victim, Services services, double extraLevel, @Nullable KnockbackConfig config) {
        KnockbackSystem kb = services.knockback();
        if (kb == null) return;
        Pos aim = event.finalSnap().aim(); // swing-filled hit: KB follows the intersecting ray, not the live look
        kb.apply(new KnockbackSnapshot(victim, true, event.attacker(), null,
                aim != null ? aim.direction() : null, config, extraLevel));
    }

    /** {@code hurtEnemy}: the main-hand weapon wears for a hit that landed. */
    public static void wear(AttackEvent event, Services services) {
        var durability = services.durability();
        if (durability != null && event.attacker() instanceof LivingEntity attacker) durability.attack(attacker, event.target());
    }

    /** The attacker's own {@code fullHitScale} slowdown, when {@code slow}, and the sprint reset. */
    public static void afterHit(AttackEvent event, boolean slow) {
        if (!(event.attacker() instanceof LivingEntity le)) return;
        double scale = event.resolvedConfig().fullHitScale();
        if (slow && scale != 1.0) MotionTracker.scaleHorizontalResidual(le, scale);
        if (le instanceof PolypPlayer op && event.resolvedConfig().suppressSprintResetEcho()) {
            op.suppressSelf(() -> op.setSprinting(false));
        } else {
            le.setSprinting(false);
        }
    }
}
