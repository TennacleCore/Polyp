package io.github.term4.polyp.mechanics.knockback;

import io.github.term4.polyp.codegen.GenerateBuilder;
import io.github.term4.polyp.config.FieldFns;
import io.github.term4.polyp.tracking.motion.LegacyVelocity;
import io.github.term4.polyp.util.Directions;
import io.github.term4.polyp.config.Config;
import io.github.term4.polyp.config.FieldValue;
import io.github.term4.polyp.mechanics.knockback.KnockbackConfigResolver.KnockbackContext;
import io.github.term4.polyp.mechanics.knockback.sync.Horizon;
import io.github.term4.polyp.mechanics.knockback.sync.KnockbackSync;
import io.github.term4.polyp.mechanics.knockback.sync.Landing;
import io.github.term4.polyp.mechanics.knockback.sync.Latency;
import io.github.term4.polyp.tracking.motion.VelocityRule;
import net.minestom.server.coordinate.Vec;
import net.minestom.server.entity.Player;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;

/** Immutable knockback config. Use {@link #builder()}, {@link #toBuilder()}. */
@GenerateBuilder
public final class KnockbackConfig extends Config<KnockbackContext, KnockbackConfig> {

    /**
     * How the position-based and look-based direction inputs combine - at the direction stage, and again when
     * base and extra add. A behavior, not a switch: the two vanilla answers are constants here, and a server
     * with a third combines the same way.
     */
    public interface DirectionMode {

        /** A direction and the strength it carries. */
        record Directed(Vec dir, double magnitude) {}

        /** Direction stage, horizontal: the position-based and look-based unit directions at {@code magnitude}. */
        Directed horizontal(Vec posH, Vec yaw, double magnitude, double yawWeight);

        /** Direction stage, vertical: the pitch-based and height-based unit directions at {@code magnitude}. */
        Directed vertical(Vec pitch, Vec posV, double magnitude, double pitchWeight, double heightWeight);

        /** Combine stage: base plus extra, horizontal components ({@code y} of the result is 0). */
        Vec combineHorizontal(Vec a, Vec b);

        /** Combine stage: base plus extra, vertical. */
        double combineVertical(Vec a, Vec b);

        /** Weighted blend of the unit directions, re-normalized; the strength stays the configured magnitude. */
        DirectionMode SCALAR = new DirectionMode() {
            @Override public Directed horizontal(Vec posH, Vec yaw, double magnitude, double yawWeight) {
                return new Directed(Directions.blend(posH, yaw, 1 - yawWeight, yawWeight, Directions::randomHorizontal), magnitude);
            }
            @Override public Directed vertical(Vec pitch, Vec posV, double magnitude, double pitchWeight, double heightWeight) {
                return new Directed(Directions.blend(pitch, posV, pitchWeight, heightWeight, () -> Directions.UP), magnitude);
            }
            @Override public Vec combineHorizontal(Vec a, Vec b) {
                double magA = Math.sqrt(a.x() * a.x() + a.z() * a.z());
                double magB = Math.sqrt(b.x() * b.x() + b.z() * b.z());
                double hNet = magA + magB;
                if (hNet < Directions.EPSILON) return Vec.ZERO;
                double sumX = a.x() + b.x(), sumZ = a.z() + b.z();
                double len = Math.sqrt(sumX * sumX + sumZ * sumZ);
                if (len < Directions.EPSILON) return Vec.ZERO;
                double s = hNet / len;
                return new Vec(sumX * s, 0, sumZ * s);
            }
            @Override public double combineVertical(Vec a, Vec b) {
                double vNet = Math.abs(a.y()) + Math.abs(b.y());
                return Math.max(-vNet, Math.min(vNet, a.y() + b.y()));
            }
        };

        /** Weighted vector sum; the resulting length IS the strength (vanilla 1.8 base+extra addition). */
        DirectionMode VECTOR_ADDITION = new DirectionMode() {
            @Override public Directed horizontal(Vec posH, Vec yaw, double magnitude, double yawWeight) {
                double posMag = magnitude * (1 - yawWeight), lookMag = magnitude * yawWeight;
                double cx = posH.x() * posMag + yaw.x() * lookMag;
                double cz = posH.z() * posMag + yaw.z() * lookMag;
                double len = Math.sqrt(cx * cx + cz * cz);
                return len < Directions.EPSILON ? new Directed(yaw, magnitude) : new Directed(new Vec(cx / len, 0, cz / len), len);
            }
            @Override public Directed vertical(Vec pitch, Vec posV, double magnitude, double pitchWeight, double heightWeight) {
                double cy = pitch.y() * magnitude * pitchWeight + posV.y() * magnitude * heightWeight;
                double len = Math.abs(cy);
                return len < Directions.EPSILON ? new Directed(Directions.UP, magnitude) : new Directed(new Vec(0, Math.signum(cy), 0), len);
            }
            @Override public Vec combineHorizontal(Vec a, Vec b) { return new Vec(a.x() + b.x(), 0, a.z() + b.z()); }
            @Override public double combineVertical(Vec a, Vec b) { return a.y() + b.y(); }
        };

        static void registerFactories() {
            FieldFns.register(DirectionMode.class, "scalar",
                    "blend the unit directions, keep the configured strength", args -> SCALAR);
            FieldFns.register(DirectionMode.class, "vector-addition",
                    "weighted vector sum; its length is the strength (vanilla 1.8)", args -> VECTOR_ADDITION);
        }
    }

    /** How a friction value applies to the reconstructed victim velocity: the coefficient {@code mot} is multiplied by. */
    @FunctionalInterface
    public interface FrictionMode {

        double coefficient(double value);

        /** {@code mot / value} - the value is a divisor (default; vanilla-style). */
        FrictionMode DIVISOR = value -> value > 0 ? 1.0 / value : 0;

        /** {@code mot * value} - the value is a multiplier, so coefficients (incl. negatives) read directly. */
        FrictionMode FACTOR = value -> value;

        static void registerFactories() {
            FieldFns.register(FrictionMode.class, "divisor", "mot / value (vanilla)", args -> DIVISOR);
            FieldFns.register(FrictionMode.class, "factor", "mot * value", args -> FACTOR);
        }
    }

    /** Replaces the friction stage (default {@link KnockbackCalculator#vanillaFriction}: {@code kb + victimVel * coeff} per axis). All vectors b/t. */
    @FunctionalInterface
    public interface FrictionRule {
        Vec apply(KnockbackConfigResolver.KnockbackContext ctx, Vec victimVelocity, Vec kb,
                  KnockbackConfigResolver.ResolvedKnockbackConfig cfg);
    }

    /** Replaces the base+extra combination stage (default {@link KnockbackCalculator#vanillaCombine}: per-{@link DirectionMode} addition). */
    @FunctionalInterface
    public interface CombineRule {
        Vec apply(KnockbackConfigResolver.KnockbackContext ctx, Vec base, Vec extra,
                  KnockbackConfigResolver.ResolvedKnockbackConfig cfg);
    }

    /** Replaces the bounds stage (default {@link KnockbackCalculator#vanillaBounds}). Runs once after the base fold
     *  ({@code afterExtra} false) and, when an extra was added, once more after it ({@code afterExtra} true). */
    @FunctionalInterface
    public interface BoundsRule {
        Vec apply(KnockbackConfigResolver.KnockbackContext ctx, Vec kb, boolean afterExtra,
                  KnockbackConfigResolver.ResolvedKnockbackConfig cfg);
    }

    /** Wire-side transform on the final velocity (b/t): runs after the pipeline, before the 1.8 quantize, and the
     *  tracker folds its output. Unset falls back to the scope's {@code VelocityConfig} wire floor. */
    @FunctionalInterface
    public interface WireRule {
        Vec apply(Vec bt);
    }

    /** Lower and upper bound for knockback components. Null means no bound. */
    public record Bounds(@Nullable Double lower, @Nullable Double upper) {
        public static Bounds of(@Nullable Double lower, @Nullable Double upper) {
            return new Bounds(lower, upper);
        }

        Bounds scaled(double by) {
            return by == 1 ? this : new Bounds(lower != null ? lower * by : null, upper != null ? upper * by : null);
        }
    }

    /** Recent-sprint window (ticks) for the melee sprint {@code +1} extra level; {@code 0} = live sprint state only. */
    public final FieldValue<KnockbackContext, Integer> sprintBuffer;
    /** Whether a sprinting melee attacker adds a level here; unset true. 26.x's ruleset adds its own, on a full charge only. */
    public final FieldValue<KnockbackContext, Boolean> sprintLevel;
    /** Base horizontal strength (b/t); vanilla 1.8 hurt-KB {@code 0.4}. */
    public final FieldValue<KnockbackContext, Double> horizontal;
    /** Base vertical strength (b/t); vanilla 1.8 {@code 0.4}. */
    public final FieldValue<KnockbackContext, Double> vertical;
    /** Extra (sprint/enchant) horizontal strength per level; vanilla 1.8 {@code 0.5}. */
    public final FieldValue<KnockbackContext, Double> extraHorizontal;
    /** Extra vertical strength (level-independent); vanilla 1.8 {@code 0.1}. */
    public final FieldValue<KnockbackContext, Double> extraVertical;
    /** Multiplies every horizontal strength and bound, whatever the preset's own; unset 1. */
    public final FieldValue<KnockbackContext, Double> horizontalScale;
    /** {@link #horizontalScale} for the vertical ones, 26.x's second lift included. */
    public final FieldValue<KnockbackContext, Double> verticalScale;
    /** Clamp on the folded base horizontal magnitude; {@code null} = none. */
    public final FieldValue<KnockbackContext, Bounds> horizontalBounds;
    /** Clamp on the folded base vertical; vanilla 1.8 caps at {@code 0.4f}. */
    public final FieldValue<KnockbackContext, Bounds> verticalBounds;
    /** Clamp applied after the extra is added (horizontal magnitude); {@code null} = none. */
    public final FieldValue<KnockbackContext, Bounds> extraHorizontalBounds;
    /** Clamp applied after the extra is added (vertical); {@code null} = none. */
    public final FieldValue<KnockbackContext, Bounds> extraVerticalBounds;
    /** Horizontal direction weight: {@code 0} = away from the attacker (position), {@code 1} = along the attacker's look. */
    public final FieldValue<KnockbackContext, Double> yawWeight;
    /** {@link #yawWeight} for the extra component; vanilla 1.8 extra is pure look ({@code 1.0}). */
    public final FieldValue<KnockbackContext, Double> extraYawWeight;
    /** Vertical direction weight from the attacker's pitch; vanilla {@code 0} (vertical is a flat add). */
    public final FieldValue<KnockbackContext, Double> pitchWeight;
    /** {@link #pitchWeight} for the extra component. */
    public final FieldValue<KnockbackContext, Double> extraPitchWeight;
    /** Vertical direction weight from the attacker-victim height difference; vanilla {@code 0}. */
    public final FieldValue<KnockbackContext, Double> heightDelta;
    /** {@link #heightDelta} for the extra component. */
    public final FieldValue<KnockbackContext, Double> extraHeightDelta;
    /** How the horizontal direction inputs combine; vanilla 1.8 = {@link DirectionMode#VECTOR_ADDITION}. */
    public final FieldValue<KnockbackContext, DirectionMode> horizontalCombine;
    /** How the vertical direction inputs combine; vanilla 1.8 = {@link DirectionMode#SCALAR}. */
    public final FieldValue<KnockbackContext, DirectionMode> verticalCombine;
    /** Horizontal friction term on the victim's reconstructed velocity (per {@link #frictionModeH}); vanilla 1.8 halves ({@code DIVISOR 2}). */
    public final FieldValue<KnockbackContext, Double> frictionH;
    /** Vertical friction term (per {@link #frictionModeV}); vanilla 1.8 halves ({@code DIVISOR 2}). */
    public final FieldValue<KnockbackContext, Double> frictionV;
    public final FieldValue<KnockbackContext, FrictionMode> frictionModeH;
    public final FieldValue<KnockbackContext, FrictionMode> frictionModeV;
    /**
     * How the friction term estimates the victim's velocity (see {@link VelocityRule}). Resolution is config override
     * -&gt; the victim's scoped profile velocity -&gt; {@link VelocityRule#DEFAULT}; prefer setting it once on a profile
     * scope. Custom {@link KnockbackComponent}s read the resolved rule via {@code ctx.victimVelocity()}.
     */
    public final FieldValue<KnockbackContext, VelocityRule> velocity;
    /**
     * Quantize the outgoing velocity to 1.8's wire grid (see {@link io.github.term4.polyp.tracking.motion.LegacyVelocity}).
     * A server-emulation knob: emulating 1.8 sends what a 1.8 server would, to all clients. Unset = enabled; disable for modern presets.
     */
    public final FieldValue<KnockbackContext, Boolean> quantizeVelocity;
    /**
     * Per-axis cap (b/t) for the quantized 1.8 wire velocity (see {@link LegacyVelocity}).
     * Only applies while {@link #quantizeVelocity} is on; unset = {@link LegacyVelocity#DEFAULT_CAP}
     * (vanilla 1.8's {@code +-3.9}). The 1.8 wire saturates near {@code +-4.0} b/t.
     */
    public final FieldValue<KnockbackContext, Double> velocityCap;
    /** Transform on the final wire velocity ({@link WireRule}); unset = none. */
    /**
     * Ticks before the victim's velocity packet goes out. A wait sends what the server's motion is by then, stepped
     * by each tick between, as a tracker pass does; players only.
     */
    @FunctionalInterface
    public interface SendDelay {

        int ticks(KnockbackContext ctx);

        SendDelay NOW = ctx -> 0;

        /**
         * 26.x: a player's melee ({@code Player.attack} sends its own) and anything a client packet causes (the tracker
         * pass after the packets) go out that tick; one from a tick (projectiles, mobs, burning) misses that pass and
         * goes next tick, stepped once.
         */
        SendDelay TRACKER = ctx -> ctx.snap().melee() && ctx.snap().source() instanceof Player || ctx.fromInput() ? 0 : 1;

        static SendDelay ticks(int ticks) {
            return ctx -> ticks;
        }

        static void registerFactories() {
            FieldFns.register(SendDelay.class, "now", "sent at once", args -> NOW);
            FieldFns.register(SendDelay.class, "tracker", "input hits at once, ticked ones a tick later (26.x)", args -> TRACKER);
            FieldFns.register(SendDelay.class, "ticks(n)", "a fixed wait", args -> ticks(args.arity(1).integer(0)));
        }
    }

    /** What the victim's knockback resistance leaves of a push: 1 keeps it whole, 0 or less cancels it. */
    @FunctionalInterface
    public interface Resistance {

        double factor(double resistance);

        /** Ignored, as Polyp's melee has always done. */
        Resistance NONE = resistance -> 1.0;

        /** 26.x {@code LivingEntity.knockback}: {@code power × (1 − resistance)}. */
        Resistance SCALE = resistance -> 1.0 - resistance;

        static void registerFactories() {
            FieldFns.register(Resistance.class, "none", "resistance ignored", args -> NONE);
            FieldFns.register(Resistance.class, "scale", "power x (1 - resistance) (26.x)", args -> SCALE);
        }
    }

    public final FieldValue<KnockbackContext, WireRule> wireRule;
    /** Whether viewers are sent a melee hit's velocity too; vanilla sends it to the victim alone. Unset: viewers too, where {@code PlayerConfig.relayVelocity} is on. */
    public final FieldValue<KnockbackContext, Boolean> meleeVelocityToViewers;
    /** Unset: {@link SendDelay#NOW}. */
    public final FieldValue<KnockbackContext, SendDelay> sendDelay;
    /**
     * Whether an airborne victim gets vertical knockback. {@code true} (1.8): always lifts. {@code false} (26.1): an
     * off-ground victim keeps its {@code motY} (the anti-juggle rule), gated on the reconstructed onGround; horizontal is unaffected.
     */
    public final FieldValue<KnockbackContext, Boolean> airborneVertical;
    /** Unset: {@link Resistance#NONE}. */
    public final FieldValue<KnockbackContext, Resistance> resistance;
    /** Knockback sync's latency source ({@link KnockbackSync#predicted}); unset = no sync. */
    public final FieldValue<KnockbackContext, Latency> syncLatency;
    /** Unset: {@code horizon(1, 0, floor, 0)}. */
    public final FieldValue<KnockbackContext, Horizon> syncHorizon;
    /** Unset: {@code arc()}. */
    public final FieldValue<KnockbackContext, Landing> syncLanding;
    /** Unset false: a victim still airborne at the horizon keeps the server's motY. */
    public final FieldValue<KnockbackContext, Boolean> syncAdvanceAirborne;
    /**
     * Pluggable transforms applied in order on the final knockback vector (b/t), after all base/extra/friction/bounds
     * logic. Each {@link KnockbackComponent} self-gates and may apply non-linear logic the base pipeline can't.
     * TODO(stages): components are post-stages only; replacing a built-in stage's formula will become per-stage knobs (see the KnockbackCalculator stages TODO).
     */
    @Nullable public final List<KnockbackComponent> customComponents;
    /** Stage replacement: the friction fold; {@code null} = vanilla math. */
    @Nullable public final FrictionRule frictionRule;
    /** Stage replacement: the base+extra combination; {@code null} = vanilla math. */
    @Nullable public final CombineRule combineRule;
    /** Stage replacement: the bounds application; {@code null} = the configured {@link Bounds} clamps. */
    @Nullable public final BoundsRule boundsRule;
    /** The full pipeline stage list ({@link KnockbackPipeline#vanilla()} to seed edits); {@code null} = vanilla order. */
    @Nullable public final List<KnockbackPipeline.Stage> stages;
    /** Replaces the sync the {@code sync*} knobs build; {@code null} = those knobs. */
    @Nullable public final KnockbackSync syncRule;
    /**
     * <b>Experimental.</b> Source the look-weighted knockback direction ({@link #yawWeight} / {@link #extraYawWeight} -
     * e.g. the vanilla sprint / Knockback-enchant extra) from the attacker's CLICK look instead of the one-packet-stale
     * server look. The attack packet carries no rotation and lands a beat before the same-tick flying packet on EVERY
     * client version (modern included), so that component normally fires along the previous tick's look; enabling this
     * applies only that tick's look before the attack, leaving the position-delta base untouched. NOT vanilla (real
     * servers keep the lag), so no preset sets it. {@code null}/false = off. Read context-free at the packet layer
     * (implemented by {@code AttackAimSync}).
     */
    @Nullable public final Boolean experimentalAimSync;

    private KnockbackConfig(Builder b) {
        super(b.subConfig);
        sprintBuffer = b.sprintBuffer;
        sprintLevel = b.sprintLevel;
        horizontal = b.horizontal;
        vertical = b.vertical;
        extraHorizontal = b.extraHorizontal;
        extraVertical = b.extraVertical;
        horizontalScale = b.horizontalScale;
        verticalScale = b.verticalScale;
        horizontalBounds = b.horizontalBounds;
        verticalBounds = b.verticalBounds;
        extraHorizontalBounds = b.extraHorizontalBounds;
        extraVerticalBounds = b.extraVerticalBounds;
        yawWeight = b.yawWeight;
        extraYawWeight = b.extraYawWeight;
        pitchWeight = b.pitchWeight;
        extraPitchWeight = b.extraPitchWeight;
        heightDelta = b.heightDelta;
        extraHeightDelta = b.extraHeightDelta;
        horizontalCombine = b.horizontalCombine;
        verticalCombine = b.verticalCombine;
        frictionH = b.frictionH;
        frictionV = b.frictionV;
        frictionModeH = b.frictionModeH;
        frictionModeV = b.frictionModeV;
        velocity = b.velocity;
        quantizeVelocity = b.quantizeVelocity;
        velocityCap = b.velocityCap;
        wireRule = b.wireRule;
        airborneVertical = b.airborneVertical;
        resistance = b.resistance;
        syncLatency = b.syncLatency;
        syncHorizon = b.syncHorizon;
        syncLanding = b.syncLanding;
        syncAdvanceAirborne = b.syncAdvanceAirborne;
        meleeVelocityToViewers = b.meleeVelocityToViewers;
        sendDelay = b.sendDelay;
        customComponents = b.customComponents;
        frictionRule = b.frictionRule;
        combineRule = b.combineRule;
        boundsRule = b.boundsRule;
        stages = b.stages;
        syncRule = b.syncRule;
        experimentalAimSync = b.experimentalAimSync;
    }

    /** Merges this config over base. */
    public KnockbackConfig fromBase(KnockbackConfig base) {
        Builder b = new Builder();
        b.subConfig(subConfig != null ? subConfig : base.subConfig);
        b.mergeKnobs(this, base);
        b.customComponents(customComponents != null ? customComponents : base.customComponents);
        b.frictionRule(frictionRule != null ? frictionRule : base.frictionRule);
        b.combineRule(combineRule != null ? combineRule : base.combineRule);
        b.boundsRule(boundsRule != null ? boundsRule : base.boundsRule);
        b.stages(stages != null ? stages : base.stages);
        b.syncRule(syncRule != null ? syncRule : base.syncRule);
        b.experimentalAimSync = experimentalAimSync != null ? experimentalAimSync : base.experimentalAimSync;
        return b.build();
    }

    public Builder toBuilder() {
        return new Builder(this);
    }

    public static Builder builder() {
        return builder(null);
    }

    public static Builder builder(@Nullable KnockbackConfig base) {
        return base != null ? new Builder(base) : new Builder();
    }

    public static final class Builder extends KnockbackConfigBuilderBase<Builder> {

        @Override protected Builder self() { return this; }

        private Function<KnockbackContext, KnockbackConfig> subConfig;
        private List<KnockbackComponent> customComponents;
        private FrictionRule frictionRule;
        private CombineRule combineRule;
        private BoundsRule boundsRule;
        private List<KnockbackPipeline.Stage> stages;
        private KnockbackSync syncRule;
        private @Nullable Boolean experimentalAimSync;

        Builder() {}

        Builder(KnockbackConfig c) {
            super(c);
            subConfig = c.subConfig;
            customComponents = c.customComponents;
            frictionRule = c.frictionRule;
            combineRule = c.combineRule;
            boundsRule = c.boundsRule;
            stages = c.stages;
            syncRule = c.syncRule;
            experimentalAimSync = c.experimentalAimSync;
        }

        public Builder subConfig(Function<KnockbackContext, KnockbackConfig> fn) { subConfig = fn; return this; }
        public Builder horizontalBounds(@Nullable Double lower, @Nullable Double upper) { horizontalBounds = FieldValue.constant(Bounds.of(lower, upper)); return this; }
        public Builder verticalBounds(@Nullable Double lower, @Nullable Double upper) { verticalBounds = FieldValue.constant(Bounds.of(lower, upper)); return this; }
        public Builder extraHorizontalBounds(@Nullable Double lower, @Nullable Double upper) { extraHorizontalBounds = FieldValue.constant(Bounds.of(lower, upper)); return this; }
        public Builder extraVerticalBounds(@Nullable Double lower, @Nullable Double upper) { extraVerticalBounds = FieldValue.constant(Bounds.of(lower, upper)); return this; }
        /** Appends to the current/inherited components (copying first, so shared lists aren't mutated). */
        public Builder addCustomComponent(KnockbackComponent component) {
            List<KnockbackComponent> list = customComponents == null ? new ArrayList<>() : new ArrayList<>(customComponents);
            list.add(component);
            customComponents = list;
            return this;
        }
        public Builder frictionRule(FrictionRule v) { frictionRule = v; return this; }
        public Builder combineRule(CombineRule v) { combineRule = v; return this; }
        public Builder boundsRule(BoundsRule v) { boundsRule = v; return this; }
        /** Replaces the whole stage list (order included); seed from {@link KnockbackPipeline#vanilla()}. */
        public Builder stages(List<KnockbackPipeline.Stage> v) { stages = v; return this; }
        public Builder syncRule(KnockbackSync v) { syncRule = v; return this; }
        /** <b>Experimental</b>, off by default: source the look-weighted knockback from the click look (see the field doc). */
        public Builder experimentalAimSync(boolean v) { experimentalAimSync = v; return this; }
        Builder customComponents(List<KnockbackComponent> v) { customComponents = v; return this; }

        public KnockbackConfig build() {
            return new KnockbackConfig(this);
        }
    }
}
