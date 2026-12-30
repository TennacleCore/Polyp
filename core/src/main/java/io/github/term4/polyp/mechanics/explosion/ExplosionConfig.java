package io.github.term4.polyp.mechanics.explosion;

import io.github.term4.polyp.codegen.GenerateBuilder;
import io.github.term4.polyp.mechanics.damage.DifficultyScaling;
import net.minestom.server.coordinate.Point;
import java.util.List;
import io.github.term4.polyp.config.Config;
import io.github.term4.polyp.config.FieldFns;
import io.github.term4.polyp.config.FieldValue;
import io.github.term4.polyp.mechanics.attribute.defense.Bypass;
import io.github.term4.polyp.mechanics.explosion.ExplosionConfigResolver.ExplosionContext;
import io.github.term4.polyp.mechanics.knockback.KnockbackConfig;
import net.minestom.server.entity.Entity;
import org.jetbrains.annotations.Nullable;

import java.util.function.Function;
import java.util.function.Predicate;

/**
 * Immutable per-explosion config (radius, damage curve, knockback, exposure). Mitigation/i-frames/death are the
 * {@code DamageSystem}'s, not configured here. Use {@link #builder()}, {@link #toBuilder()}.
 *
 * <p>Two knockback paths: {@link #baseKnockback} &gt; 0 = a radial base toward {@code feet+baseHeight} plus the push,
 * SET as one velocity (Hypixel); {@code 0} = the vanilla hurt-KB fold ({@link #damageKnockback}) plus the push.
 */
@GenerateBuilder
public final class ExplosionConfig extends Config<ExplosionContext, ExplosionConfig> {

    /** Which cells the incendiary pass may light. */
    @FunctionalInterface
    public interface FireScope {

        /** @param selected every cell the blast reached; {@code broken} the ones a block was actually removed from */
        List<Point> cells(List<Point> selected, List<Point> broken);

        /** Every selected cell (vanilla) - fire can land on intact surfaces the blast merely reached. */
        FireScope SELECTED = (selected, broken) -> selected;
        /** Only cells a block was actually broken in (Hypixel fireballs) - a blast on unbroken ground lights nothing. */
        FireScope BROKEN = (selected, broken) -> broken;

        static void registerFactories() {
            FieldFns.register(FireScope.class, "selected", "any cell the blast reached (vanilla)", args -> SELECTED);
            FieldFns.register(FireScope.class, "broken", "only cells a block was broken in", args -> BROKEN);
        }
    }

    /** Default radius for the no-power {@code explode} overloads; an explicit call power wins. */
    public final FieldValue<ExplosionContext, Double> power;
    /** Damage-curve constant: 8.0 (1.8) or 7.0 (modern). */
    public final FieldValue<ExplosionContext, Double> damageConstant;
    /** Floor the per-entity damage to an int (1.8 parity). */
    public final FieldValue<ExplosionContext, Boolean> floorDamage;
    /** How a living target's damage is decided ({@link DamageModel}); default {@link ExplosionDamage#CURVE}. */
    public final FieldValue<ExplosionContext, DamageModel> damageModel;
    /** Damage this blast deals to a DROPPED ITEM; unset = the same curve amount a player takes. */
    public final FieldValue<ExplosionContext, Double> itemDamage;
    /** Mitigation the explosion damage skips (e.g. armor points only); {@code null} = normal mitigation. */
    public final @Nullable Bypass damageBypass;
    /** What this explosion does to blocks; {@code null} = breaks none. Resolved per blast, so one config can swap the
     *  whole policy by source (MineMen: fireball = radius ball, TNT = rays). */
    public final FieldValue<ExplosionContext, BlockBreaking> blockBreaking;
    /** ANDed onto {@link #blockBreaking}'s own rule - narrows a preset (only player-placed blocks) without rebuilding it. */
    public final FieldValue<ExplosionContext, BlockBreaking.BreakRule> breakRule;
    /** Ticks between the push landing and the blocks going (MineMen 1: a head hitter stands for the tick the client integrates it); 0 = the same tick, as vanilla. */
    public final FieldValue<ExplosionContext, Integer> blockBreakDelayTicks;
    /** Scale on the radial falloff push ({@code impact · multiplier}); vanilla 1.0. */
    public final FieldValue<ExplosionContext, Double> knockbackMultiplier;
    /** What the victim's gear takes off the push; default {@link PushReduction#NONE}. */
    public final FieldValue<ExplosionContext, PushReduction> pushReduction;
    /** Damage-knockback on a fresh hit (before the push): 1.8's {@code a()}; {@code null} = none, the push alone (26's {@code #no_knockback}). Only used when {@link #baseKnockback} is 0. */
    public final @Nullable KnockbackConfig damageKnockback;
    /** Client-applied push (an impulse behind the explosion packet) when the velocity path doesn't fire (default, vanilla); false = velocity-only, blocked hits get nothing (MineMen sends an all-zero packet). */
    public final FieldValue<ExplosionContext, Boolean> packetPush;
    /** Radial base magnitude, toward {@link #baseHeight} above the feet ({@link #baseScale} shapes the axes). 0 = use {@link #damageKnockback}. */
    public final FieldValue<ExplosionContext, Double> baseKnockback;
    /** Height above the feet the radial {@link #baseKnockback} aims at; default 1.0. */
    public final FieldValue<ExplosionContext, Double> baseHeight;
    /** Per-direction scaling of the base; {@code null} = isotropic. */
    public final @Nullable RadialScale baseScale;
    /** {@link #baseScale} while the block under the feet's center is air; {@code null} = {@link #baseScale} (Hypixel sets it). */
    public final @Nullable RadialScale baseScaleOverAir;
    /** {@link #baseScale} for a blast below the feet with a block under them; {@code null} = {@link #baseScale}. */
    public final @Nullable RadialScale baseScaleUnderFeet;
    /** Line-of-sight exposure rays (default {@code MODERN}); 1.8 rays differ at block-edge shadows, {@code NONE} = full exposure. */
    public final FieldValue<ExplosionContext, ExplosionExposure.Rays> exposure;
    /** Where the exposure samples sit on the box; default {@code CENTERED} (1.8+), {@code EDGE} = 1.7's (Hypixel). */
    public final FieldValue<ExplosionContext, ExplosionExposure.Grid> exposureGrid;
    /** Hypixel KB gate: below this falloff {@link ExplosionCalculator#impact impact}, no explosion KB (only the projectile KB). {@code null} = no gate; Hypixel ≈ 0.435. */
    public final FieldValue<ExplosionContext, Double> knockbackImpactFloor;
    /** Carried on {@code ExplosionEvent} for a block/fire listener; the library itself never sets fire. */
    public final FieldValue<ExplosionContext, Boolean> fire;
    /** Non-living victims' exposure rays ignore the cells this blast breaks (MineMen: a fireball inside a wool floor still shoves the TNT beside it full strength). Players unaffected. */
    public final FieldValue<ExplosionContext, Boolean> exposureAfterBreak;
    /** Where {@link #fire} lands; {@code null} = {@link FireScope#SELECTED} (vanilla). */
    public final FieldValue<ExplosionContext, FireScope> fireScope;
    /** Whether the source entity is hit by its own explosion (vanilla excludes it). */
    public final FieldValue<ExplosionContext, Boolean> affectsSource;
    /** Which entities the explosion knocks back. {@code null} = players + non-living physics entities (TNT etc.); e.g. {@code e -> e instanceof Player} restores player-only. */
    public final @Nullable Predicate<Entity> knockbackTargets;
    /** Projectiles the blast hands to its source's owner (vanilla {@code #redirectable_projectile}); {@code null} = none. */
    public final @Nullable Predicate<Entity> redirects;
    /** Height over the victim's feet the push comes from; {@code null} = {@link PushEyes#modern}. */
    public final @Nullable Function<Entity, Double> pushEye;

    /** The world's difficulty on a player's blast damage, before armor. {@code null} = none (the networks' captured numbers have theirs in them). */
    public final FieldValue<ExplosionContext, DifficultyScaling> difficultyScaling;

    private ExplosionConfig(Builder b) {
        super(b.subConfig);
        power = b.power;
        damageConstant = b.damageConstant;
        floorDamage = b.floorDamage;
        damageModel = b.damageModel;
        difficultyScaling = b.difficultyScaling;
        itemDamage = b.itemDamage;
        damageBypass = b.damageBypass;
        blockBreaking = b.blockBreaking;
        breakRule = b.breakRule;
        blockBreakDelayTicks = b.blockBreakDelayTicks;
        knockbackMultiplier = b.knockbackMultiplier;
        pushReduction = b.pushReduction;
        damageKnockback = b.damageKnockback;
        packetPush = b.packetPush;
        baseKnockback = b.baseKnockback;
        baseHeight = b.baseHeight;
        baseScale = b.baseScale;
        baseScaleOverAir = b.baseScaleOverAir;
        baseScaleUnderFeet = b.baseScaleUnderFeet;
        exposure = b.exposure;
        exposureGrid = b.exposureGrid;
        knockbackImpactFloor = b.knockbackImpactFloor;
        fire = b.fire;
        exposureAfterBreak = b.exposureAfterBreak;
        fireScope = b.fireScope;
        affectsSource = b.affectsSource;
        knockbackTargets = b.knockbackTargets;
        redirects = b.redirects;
        pushEye = b.pushEye;
    }

    /** Merges this config over base. */
    public ExplosionConfig fromBase(ExplosionConfig base) {
        Builder b = new Builder();
        b.mergeKnobs(this, base);
        return b
                .subConfig(subConfig != null ? subConfig : base.subConfig)
                .damageBypass(damageBypass != null ? damageBypass : base.damageBypass)
                .baseScale(baseScale != null ? baseScale : base.baseScale)
                .baseScaleOverAir(baseScaleOverAir != null ? baseScaleOverAir : base.baseScaleOverAir)
                .baseScaleUnderFeet(baseScaleUnderFeet != null ? baseScaleUnderFeet : base.baseScaleUnderFeet)
                .damageKnockback(damageKnockback != null ? damageKnockback : base.damageKnockback)
                .knockbackTargets(knockbackTargets != null ? knockbackTargets : base.knockbackTargets)
                .redirects(redirects != null ? redirects : base.redirects)
                .pushEye(pushEye != null ? pushEye : base.pushEye)
                .build();
    }

    public Builder toBuilder() { return new Builder(this); }

    public static Builder builder() { return new Builder(); }

    public static Builder builder(@Nullable ExplosionConfig base) {
        return base != null ? new Builder(base) : new Builder();
    }

    public static final class Builder extends ExplosionConfigBuilderBase<Builder> {

        @Override protected Builder self() { return this; }
        private Function<ExplosionContext, ExplosionConfig> subConfig;
        private Bypass damageBypass;
        private RadialScale baseScale;
        private RadialScale baseScaleOverAir;
        private RadialScale baseScaleUnderFeet;
        private KnockbackConfig damageKnockback;
        private Predicate<Entity> knockbackTargets;
        private Predicate<Entity> redirects;
        private Function<Entity, Double> pushEye;

        Builder() {}

        Builder(ExplosionConfig c) {
            super(c);
            subConfig = c.subConfig;
            damageBypass = c.damageBypass;
            baseScale = c.baseScale;
            baseScaleOverAir = c.baseScaleOverAir;
            baseScaleUnderFeet = c.baseScaleUnderFeet;
            damageKnockback = c.damageKnockback;
            knockbackTargets = c.knockbackTargets;
            redirects = c.redirects;
            pushEye = c.pushEye;
        }

        public Builder subConfig(Function<ExplosionContext, ExplosionConfig> fn) { subConfig = fn; return this; }
        public Builder damageBypass(Bypass v) { damageBypass = v; return this; }
        public Builder baseScale(RadialScale v) { baseScale = v; return this; }
        public Builder baseScaleOverAir(RadialScale v) { baseScaleOverAir = v; return this; }
        public Builder baseScaleUnderFeet(RadialScale v) { baseScaleUnderFeet = v; return this; }
        public Builder damageKnockback(KnockbackConfig v) { damageKnockback = v; return this; }
        public Builder knockbackTargets(Predicate<Entity> v) { knockbackTargets = v; return this; }
        public Builder redirects(Predicate<Entity> v) { redirects = v; return this; }
        public Builder pushEye(Function<Entity, Double> v) { pushEye = v; return this; }

        public ExplosionConfig build() { return new ExplosionConfig(this); }
    }
}
