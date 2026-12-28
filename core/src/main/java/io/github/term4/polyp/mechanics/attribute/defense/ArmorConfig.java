package io.github.term4.polyp.mechanics.attribute.defense;

import net.minestom.server.entity.LivingEntity;
import net.minestom.server.entity.attribute.Attribute;
import net.minestom.server.item.ItemStack;
import org.jetbrains.annotations.Nullable;

/**
 * The armor defense stage: reduces incoming damage by the victim's {@code ARMOR} (plus {@code ARMOR_TOUGHNESS} in 26).
 * Points come from the Minestom attribute and are identical across versions; the version is the {@link Formula}.
 * Per-type opt-out is the damage side's {@code bypassArmor} flag.
 */
public final class ArmorConfig {

    public enum Formula {
        /** 1.8 {@code applyArmorModifier}: {@code damage × (25 − armor) / 25} (no toughness). */
        LEGACY_LINEAR,
        /** 26 {@code CombatRules.getDamageAfterAbsorb}: {@code damage × (1 − clamp(armor − damage/(2+toughness/4), armor×0.2, 20)/25)}. */
        MODERN_TOUGHNESS
    }

    /** 26 {@code EnchantmentHelper.modifyArmorEffectiveness}: rewrites the fraction armor takes off, clamped to [0, 1] after. */
    @FunctionalInterface
    public interface Effectiveness {
        float fraction(ItemStack weapon, LivingEntity victim, float fraction);
    }

    private final @Nullable Boolean enabled;
    private final @Nullable Formula formula;
    private final @Nullable Effectiveness effectiveness;

    private ArmorConfig(Builder b) {
        this.enabled = b.enabled;
        this.formula = b.formula;
        this.effectiveness = b.effectiveness;
    }

    /** Default {@code true}. */
    public boolean enabled() { return enabled == null || enabled; }

    /** Default {@link Formula#LEGACY_LINEAR}. */
    public Formula formula() { return formula != null ? formula : Formula.LEGACY_LINEAR; }

    /** Unset = armor counts in full. Read only for a hit with a weapon. */
    public @Nullable Effectiveness effectiveness() { return effectiveness; }

    public float damageAfterArmor(LivingEntity victim, float damage) {
        return damageAfterArmor(victim, damage, null);
    }

    public float damageAfterArmor(LivingEntity victim, float damage, @Nullable ItemStack weapon) {
        if (damage <= 0) return damage;
        int armor = (int) victim.getAttributeValue(Attribute.ARMOR);
        if (weapon != null && !weapon.isAir() && effectiveness != null) {
            float fraction = switch (formula()) {
                case LEGACY_LINEAR -> armor / 25.0F;
                case MODERN_TOUGHNESS -> modernFraction(damage, armor, (float) victim.getAttributeValue(Attribute.ARMOR_TOUGHNESS));
            };
            float modified = clamp(effectiveness.fraction(weapon, victim, fraction), 0.0F, 1.0F);
            return damage * (1.0F - modified);
        }
        return switch (formula()) {
            case LEGACY_LINEAR -> legacy(damage, armor);
            case MODERN_TOUGHNESS -> modern(damage, armor, (float) victim.getAttributeValue(Attribute.ARMOR_TOUGHNESS));
        };
    }

    /** 1.8 {@code applyArmorModifier}, float-exact. */
    public static float legacy(float damage, int armor) {
        return damage * (float) (25 - armor) / 25.0F;
    }

    /** 26 {@code CombatRules.getDamageAfterAbsorb} with no weapon, float-exact. */
    public static float modern(float damage, int armor, float toughness) {
        return damage * (1.0F - modernFraction(damage, armor, toughness));
    }

    private static float modernFraction(float damage, int armor, float toughness) {
        float armorF = armor;
        float f = 2.0F + toughness / 4.0F;
        return clamp(armorF - damage / f, armorF * 0.2F, 20.0F) / 25.0F;
    }

    /** Vanilla {@code Mth.clamp}. */
    private static float clamp(float v, float min, float max) {
        return Math.max(min, Math.min(max, v));
    }

    /** Merges this over {@code base}: set fields win. */
    public ArmorConfig fromBase(ArmorConfig base) {
        Builder b = new Builder();
        b.enabled = enabled != null ? enabled : base.enabled;
        b.formula = formula != null ? formula : base.formula;
        b.effectiveness = effectiveness != null ? effectiveness : base.effectiveness;
        return b.build();
    }

    public static Builder builder() { return new Builder(); }

    public static final class Builder {
        private Boolean enabled;
        private Formula formula;
        private Effectiveness effectiveness;

        public Builder enabled(Boolean v) { enabled = v; return this; }
        public Builder formula(Formula v) { formula = v; return this; }
        public Builder effectiveness(Effectiveness v) { effectiveness = v; return this; }

        public ArmorConfig build() { return new ArmorConfig(this); }
    }
}
