package io.github.term4.polyp.mechanics.damage;

import io.github.term4.polyp.MechanicsProfile;
import io.github.term4.polyp.codegen.GenerateBuilder;
import io.github.term4.polyp.mechanics.containers.Spill;
import net.minestom.server.entity.Entity;
import io.github.term4.polyp.config.SubjectContext;
import io.github.term4.polyp.config.Config;
import io.github.term4.polyp.config.FieldValue;
import io.github.term4.polyp.config.KeySet;
import net.minestom.server.entity.LivingEntity;
import org.jetbrains.annotations.Nullable;

import java.util.function.Function;

/**
 * Config for the death/respawn cleanup and what the inventory does at death. Assigned per scope via the
 * {@link MechanicsProfile} {@code DEATH} member and resolved per-victim by
 * {@code DamageSystem} on the death path. An unset knob reads as its vanilla default (on / 20-tick animation / drop).
 */
@GenerateBuilder
public final class DeathConfig extends Config<DeathConfig.DeathContext, DeathConfig> {

    public record DeathContext(LivingEntity victim) implements SubjectContext {
        @Override public @Nullable Entity subject() { return victim(); }
}

    public final @Nullable FieldValue<DeathContext, Boolean> clearEffects;
    public final @Nullable FieldValue<DeathContext, Boolean> resetMechanicsState;
    public final @Nullable FieldValue<DeathContext, Boolean> hideCorpse;
    public final @Nullable FieldValue<DeathContext, Integer> deathAnimationTicks;
    public final @Nullable FieldValue<DeathContext, Spill> spill;
    public final @Nullable FieldValue<DeathContext, KeySet> spilled;
    public final @Nullable FieldValue<DeathContext, Spill.Throw> dropThrow;
    public final @Nullable FieldValue<DeathContext, Boolean> vanishingCurse;
    public final @Nullable FieldValue<DeathContext, Boolean> deathProtection;
    public final @Nullable FieldValue<DeathContext, Float> deathProtectionHealth;
    public final @Nullable FieldValue<DeathContext, KeySet> deathProtectionClears;

    private DeathConfig(Builder b) {
        super(b.subConfig);
        this.clearEffects = b.clearEffects;
        this.resetMechanicsState = b.resetMechanicsState;
        this.hideCorpse = b.hideCorpse;
        this.deathAnimationTicks = b.deathAnimationTicks;
        this.spill = b.spill;
        this.spilled = b.spilled;
        this.dropThrow = b.dropThrow;
        this.vanishingCurse = b.vanishingCurse;
        this.deathProtection = b.deathProtection;
        this.deathProtectionHealth = b.deathProtectionHealth;
        this.deathProtectionClears = b.deathProtectionClears;
    }

    /** Clear active potion effects on death (Minestom's {@code kill()} doesn't). Unset = on. */
    public @Nullable Boolean clearEffects(DeathContext ctx) { return resolve(clearEffects, ctx); }

    /** Reset fire, velocity, drowning air, and stuck arrows on death. Unset = on. */
    public @Nullable Boolean resetMechanicsState(DeathContext ctx) { return resolve(resetMechanicsState, ctx); }

    /** Hide the health-0 body from viewers until respawn (Minestom keeps broadcasting it). Unset = on. */
    public @Nullable Boolean hideCorpse(DeathContext ctx) { return resolve(hideCorpse, ctx); }

    /** Ticks the death animation plays before {@link #hideCorpse} removes the body. Unset = 20. */
    public @Nullable Integer deathAnimationTicks(DeathContext ctx) { return resolve(deathAnimationTicks, ctx); }

    /** What a player's inventory does at death; {@link Spill#KEEP} is keepInventory, and PACK drops. Unset = drop. */
    public @Nullable Spill spill(DeathContext ctx) { return resolve(spill, ctx); }

    /** Which items the spill takes, by item key; the rest stay in the inventory. Unset = all. */
    public @Nullable KeySet spilled(DeathContext ctx) { return resolve(spilled, ctx); }

    /** How the drops leave the body. Unset = {@link Spill.Throw#PLAYER}. */
    public @Nullable Spill.Throw dropThrow(DeathContext ctx) { return resolve(dropThrow, ctx); }

    /** Curse of Vanishing items are destroyed instead of dropped, as from 1.11. Unset = on. */
    public @Nullable Boolean vanishingCurse(DeathContext ctx) { return resolve(vanishingCurse, ctx); }

    /** A held {@code death_protection} item (a totem) takes the killing blow, as from 1.11. Unset = off. */
    public @Nullable Boolean deathProtection(DeathContext ctx) { return resolve(deathProtection, ctx); }

    /** The health a saved body is left with. Unset = 1. */
    public @Nullable Float deathProtectionHealth(DeathContext ctx) { return resolve(deathProtectionHealth, ctx); }

    /** Which effects a {@code clear_all_effects} death effect removes, by effect key. Unset = all. */
    public @Nullable KeySet deathProtectionClears(DeathContext ctx) { return resolve(deathProtectionClears, ctx); }

    /** Merges this config over {@code base}. */
    public DeathConfig fromBase(DeathConfig base) {
        Builder b = new Builder();
        b.mergeKnobs(this, base);
        b.subConfig = subConfig != null ? subConfig : base.subConfig;
        return b.build();
    }

    public Builder toBuilder() { return new Builder(this); }
    public static Builder builder() { return new Builder(); }
    public static Builder builder(@Nullable DeathConfig base) { return base != null ? new Builder(base) : new Builder(); }

    public static final class Builder extends DeathConfigBuilderBase<Builder> {

        @Override protected Builder self() { return this; }
        private Function<DeathContext, DeathConfig> subConfig;

        Builder() {}

        Builder(DeathConfig c) {
            super(c);
            subConfig = c.subConfig;
        }

        public Builder subConfig(Function<DeathContext, DeathConfig> fn) { subConfig = fn; return this; }

        public DeathConfig build() { return new DeathConfig(this); }
    }
}
