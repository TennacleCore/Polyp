package io.github.term4.polyp.mechanics.attack;

import io.github.term4.polyp.codegen.GenerateBuilder;
import io.github.term4.polyp.presets.vanilla18.Attack;
import io.github.term4.polyp.api.event.attack.AttackEvent;
import io.github.term4.polyp.config.Config;
import io.github.term4.polyp.config.FieldValue;
import io.github.term4.polyp.mechanics.attack.AttackConfigResolver.AttackContext;
import org.jetbrains.annotations.Nullable;

import java.util.function.Function;

/**
 * Immutable attack config. Use {@link #builder()}, {@link #toBuilder()}. Minimal by design - the {@link #ruleset}
 * processor owns the attack behavior; this only selects it.
 */
@GenerateBuilder
public final class AttackConfig extends Config<AttackContext, AttackConfig> {

    /** Vanilla 1.8 attacker self-slowdown on a landed sprint/enchant hit ({@code motX/motZ *= 0.6}). */
    public static final double VANILLA_FULL_HIT_SCALE = 0.6;
    public static final double VANILLA_REACH_PADDING = 3.0;
    /** MineMen's half block over {@link #VANILLA_REACH_PADDING}: they would rather take a laggy hit than eat one. */
    public static final double MINEMEN_REACH_PADDING = VANILLA_REACH_PADDING + 0.5;
    /** Scrims goes further still: a practice server refusing a hit is worse than one landing late. */
    public static final double SCRIMS_REACH_PADDING = VANILLA_REACH_PADDING + 4.0;
    /** Paper 1.8.8 (CraftBukkit's {@code player.dead}): until the corpse goes, 20 ticks after the death. */
    public static final int PAPER_DEAD_HIT_TICKS = 20;
    /** 26.2: nothing lands from the death to the respawn. */
    public static final int MODERN_DEAD_HIT_TICKS = 0;

    public final FieldValue<AttackContext, Boolean> enabled;
    public final FieldValue<AttackContext, AttackEvent.AttackRule.Ruleset> ruleset;
    public final FieldValue<AttackContext, AttackEvent.CriticalRule> criticalRule;
    /** Arms the {@link FakeHits} swing fill for attackers in this scope; {@code null} = off (the compat layer may still fill bare fists). */
    public final @Nullable FakeHitConfig fakeHits;
    /** Arms {@link SwingStrikes} for attackers in this scope; {@code null} = off. */
    public final @Nullable SwingStrikeConfig swingStrikes;
    /**
     * Attacker self-slowdown on their own tracked horizontal velocity; affects only their next knockback's friction
     * fold, never the damage/KB dealt. {@code 1.0} = none; vanilla {@link #VANILLA_FULL_HIT_SCALE}.
     */
    public final FieldValue<AttackContext, Double> fullHitScale;
    /**
     * Keeps the attack's own sprint reset off the attacker's own client: the hit still ends their sprint, and
     * viewers still see it, but their prediction is left alone. A deliberate deviation - vanilla echoes it back,
     * which costs the attacker a tick of stutter mid-combo. Off by default; the network presets turn it on.
     */
    public final FieldValue<AttackContext, Boolean> suppressSprintResetEcho;
    /**
     * Vanilla's server gate: eye to the target's box within {@code entity_interaction_range + padding} (modern 3.0;
     * 1.8's 6-block rule lands the same). {@code null}/negative = off. Minestom's own gate
     * ({@code minestom.enforce-entity-interaction-range}, range + 1) runs first while on: a host turns it off or
     * nothing above 1 applies.
     */
    public final @Nullable FieldValue<AttackContext, Double> reachPadding;
    /** How long a dead attacker's hits still land, in ticks after its death; {@code null}/negative = always, as vanilla 1.8.8. */
    public final @Nullable FieldValue<AttackContext, Integer> deadHitTicks;
    /** 1.8's use-entity gate on top of reach: feet within 6 blocks with the eyes in sight, else 3. 26.1 dropped it. */
    public final FieldValue<AttackContext, Boolean> legacySightGate;
    /** The 1.9+ attack charge ({@code AttackEvent.strength}) and {@code minimum_attack_charge}; off reads every hit full. */
    public final FieldValue<AttackContext, Boolean> charge;
    /** 26.x weapon uses, handed to the ruleset: a spear's stab and held charge. */
    public final FieldValue<AttackContext, Boolean> weaponUses;
    /** {@code null} = riptide tridents get no handling. */
    public final @Nullable FieldValue<AttackContext, RiptideConfig> riptide;
    /** {@code null} = smashing weapons hit plainly. */
    public final @Nullable FieldValue<AttackContext, MaceConfig> mace;
    /** {@code null} = no enchantment throws the attacker after a swing. */
    public final @Nullable FieldValue<AttackContext, LungeConfig> lunge;

    private AttackConfig(Builder b) {
        super(b.subConfig);
        enabled = b.enabled;
        ruleset = b.ruleset;
        criticalRule = b.criticalRule;
        fakeHits = b.fakeHits;
        swingStrikes = b.swingStrikes;
        fullHitScale = b.fullHitScale;
        suppressSprintResetEcho = b.suppressSprintResetEcho;
        reachPadding = b.reachPadding;
        deadHitTicks = b.deadHitTicks;
        legacySightGate = b.legacySightGate;
        charge = b.charge;
        weaponUses = b.weaponUses;
        riptide = b.riptide;
        mace = b.mace;
        lunge = b.lunge;
    }

    /** Merges this config over base. */
    public AttackConfig fromBase(AttackConfig base) {
        Builder b = new Builder();
        b.mergeKnobs(this, base);
        return b
                .subConfig(subConfig != null ? subConfig : base.subConfig)
                .fakeHits(fakeHits != null ? fakeHits : base.fakeHits)
                .swingStrikes(swingStrikes != null ? swingStrikes : base.swingStrikes)
                .build();
    }

    public Builder toBuilder() { return new Builder(this); }

    public static Builder builder() { return builder(null); }
    public static Builder builder(@Nullable AttackConfig base) { return base != null ? new Builder(base) : new Builder(); }

    public static AttackConfig defaultConfig() { return builder().build(); }

    public static final class Builder extends AttackConfigBuilderBase<Builder> {

        @Override protected Builder self() { return this; }
        private Function<AttackContext, AttackConfig> subConfig;
        private FakeHitConfig fakeHits;
        private SwingStrikeConfig swingStrikes;

        Builder() {
            enabled = FieldValue.constant(true);
            ruleset = FieldValue.constant(Attack.ruleset());
            fullHitScale = FieldValue.constant(VANILLA_FULL_HIT_SCALE);
            suppressSprintResetEcho = FieldValue.constant(false);
            reachPadding = FieldValue.constant(VANILLA_REACH_PADDING);
            deadHitTicks = FieldValue.constant(PAPER_DEAD_HIT_TICKS);
            legacySightGate = FieldValue.constant(false);
            charge = FieldValue.constant(false);
            weaponUses = FieldValue.constant(false);
        }

        Builder(AttackConfig c) {
            super(c);
            subConfig = c.subConfig;
            fakeHits = c.fakeHits;
            swingStrikes = c.swingStrikes;
        }

        public Builder subConfig(Function<AttackContext, AttackConfig> fn) { subConfig = fn; return this; }

        public Builder fakeHits(@Nullable FakeHitConfig v) { fakeHits = v; return this; }

        public Builder swingStrikes(@Nullable SwingStrikeConfig v) { swingStrikes = v; return this; }

        public AttackConfig build() { return new AttackConfig(this); }
    }
}
