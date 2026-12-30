package io.github.term4.polyp.tracking.motion;

import io.github.term4.polyp.MechanicsKeys;
import io.github.term4.polyp.Polyp;
import io.github.term4.polyp.Services;
import io.github.term4.polyp.world.MechanicsWorld;
import io.github.term4.polyp.util.tick.TickScaler;
import net.minestom.server.collision.Aerodynamics;
import net.minestom.server.collision.PhysicsUtils;
import net.minestom.server.coordinate.Vec;
import net.minestom.server.entity.Entity;
import net.minestom.server.entity.Player;
import org.jetbrains.annotations.Nullable;

import java.util.function.Function;

/**
 * Strategy for estimating an entity's velocity (b/t) for the knockback friction term. The base rule is
 * {@link #simulated(VelocityConfig) simulated}: the reconstructed server-tracked velocity (vanilla
 * {@code motX/motY/motZ}) - vertical from {@link MotionTracker}'s motY sim, horizontal from its impulse residual +
 * entity push + fluid flow. Configured per preset via {@link VelocityConfig}; {@link #split} mixes two rules per axis.
 * Functional, so a from-scratch lambda works.
 */
@FunctionalInterface
public interface VelocityRule {

    /** Estimated velocity (b/t) for the knockback friction term. */
    Vec estimate(VelocityContext ctx);

    /**
     * The reconstruction toggles {@link MotionTracker} reads off this rule. {@code null} = gate defaults (media
     * handling on, flow off). The seam that makes a custom rule first-class; arc knobs live in {@code arc}.
     */
    default @Nullable VelocityConfig reconstructionConfig() { return null; }

    VelocityRule DEFAULT = new Simulated(VelocityConfig.defaults());

    /** The entity's server-tracked motion (b/t) through its scope's rule. */
    static Vec tracked(Entity entity, Services services) {
        VelocityRule rule = services.profiles().resolve(entity, MechanicsKeys.VELOCITY);
        return (rule != null ? rule : DEFAULT).estimate(VelocityContext.of(entity, services.sprintTracker()));
    }

    /** The one default instance: {@code FieldFns.nameOf} must find the registered {@code simulated} again. */
    static VelocityRule simulated() { return DEFAULT; }

    static VelocityRule simulated(VelocityConfig cfg) { return new Simulated(cfg); }

    /** Exposes its {@link VelocityConfig} so {@link MotionTracker} can read the toggles. */
    record Simulated(VelocityConfig config) implements VelocityRule {
        @Override public Vec estimate(VelocityContext ctx) { return arc(ctx, config); }
        @Override public VelocityConfig reconstructionConfig() { return config; }
    }

    private static @Nullable VelocityConfig configOf(@Nullable VelocityRule rule) {
        return rule == null ? null : rule.reconstructionConfig();
    }

    /** On without a config. */
    static boolean fluidPhysicsEnabled(@Nullable VelocityRule rule, VelocityContext ctx) {
        VelocityConfig c = configOf(rule);
        return c == null || c.fluidPhysics(ctx);
    }

    /** On without a config. */
    static boolean climbPhysicsEnabled(@Nullable VelocityRule rule, VelocityContext ctx) {
        VelocityConfig c = configOf(rule);
        return c == null || c.climbPhysics(ctx);
    }

    /** On without a config. */
    static boolean webPhysicsEnabled(@Nullable VelocityRule rule, VelocityContext ctx) {
        VelocityConfig c = configOf(rule);
        return c == null || c.webPhysics(ctx);
    }

    /** Off without a config: a from-scratch rule never inherits the flow residual. */
    static boolean flowPushEnabled(@Nullable VelocityRule rule, VelocityContext ctx) {
        VelocityConfig c = configOf(rule);
        return c != null && c.flowPush(ctx);
    }

    /** On without a config: a config-less rule reads it through the context. */
    static boolean entityPushEnabled(@Nullable VelocityRule rule, VelocityContext ctx) {
        VelocityConfig c = configOf(rule);
        return c == null || c.entityPush(ctx);
    }

    /** {@code LEGACY} without a config. */
    static FluidFlow.Model flowModel(@Nullable VelocityRule rule, VelocityContext ctx) {
        VelocityConfig c = configOf(rule);
        return c != null ? c.flowModel(ctx) : FluidFlow.Model.LEGACY;
    }

    /** {@code LEGACY} without a config. Read once per tick. */
    static ClimbModel climbModel(@Nullable VelocityRule rule, VelocityContext ctx) {
        VelocityConfig c = configOf(rule);
        return c != null ? c.climbModel(ctx) : ClimbModel.LEGACY;
    }

    /** {@code VANILLA} without a config. Read once per tick. */
    static GlideModel glideModel(@Nullable VelocityRule rule, VelocityContext ctx) {
        VelocityConfig c = configOf(rule);
        return c != null ? c.glideModel(ctx) : GlideModel.VANILLA;
    }

    static NearZero nearZero(@Nullable VelocityRule rule, VelocityContext ctx) { return configFor(rule).nearZero(ctx); }

    static JumpModel jumpModel(@Nullable VelocityRule rule, VelocityContext ctx) { return configFor(rule).jumpModel(ctx); }

    static BounceModel bounceModel(@Nullable VelocityRule rule, VelocityContext ctx) { return configFor(rule).bounceModel(ctx); }

    /** Read once per tick. */
    static Aerodynamics aerodynamics(@Nullable VelocityRule rule, VelocityContext ctx) {
        return configFor(rule).aerodynamics(ctx);
    }

    /** {@link VelocityConfig#aerodynamics} for {@code entity} under its resolved rule. */
    static Aerodynamics aerodynamicsOf(Entity entity) {
        return configFor(resolvedRule(entity)).aerodynamics(VelocityContext.of(entity));
    }

    /** {@link VelocityConfig#floatLiterals} for {@code entity} under {@code world}'s rule, for an entity not yet spawned. */
    static boolean floatLiterals(@Nullable MechanicsWorld world, Entity entity) {
        Polyp polyp = Polyp.getInstance();
        VelocityRule rule = polyp.isInitialized() ? polyp.profiles().resolveWorld(world, MechanicsKeys.VELOCITY) : null;
        return configFor(rule).floatLiterals(VelocityContext.of(entity));
    }

    /** {@code literal} widened from float when {@code entity}'s rule says 1.8 wrote it as one. */
    static double literal(Entity entity, double literal) {
        return configFor(resolvedRule(entity)).floatLiterals(VelocityContext.of(entity)) ? VelocityConfig.widen(literal) : literal;
    }

    private static @Nullable VelocityRule resolvedRule(Entity entity) {
        Polyp polyp = Polyp.getInstance();
        return polyp.isInitialized() ? polyp.profiles().resolve(entity, MechanicsKeys.VELOCITY) : null;
    }

    private static VelocityConfig configFor(@Nullable VelocityRule rule) {
        VelocityConfig c = configOf(rule);
        return c != null ? c : VelocityConfig.DEFAULTS;
    }

    /** Off (1.8) without a config. */
    static boolean modernBlockPhysicsEnabled(@Nullable VelocityRule rule, VelocityContext ctx) {
        VelocityConfig c = configOf(rule);
        return c != null && c.modernBlockPhysics(ctx);
    }

    /** Off without a config. */
    static boolean flowLavaEnabled(@Nullable VelocityRule rule, VelocityContext ctx) {
        VelocityConfig c = configOf(rule);
        return c != null && c.flowLava(ctx);
    }

    /** Off without a config. */
    static boolean motYOnMovePacketEnabled(@Nullable VelocityRule rule, VelocityContext ctx) {
        VelocityConfig c = configOf(rule);
        return c != null && c.motYOnMovePacket(ctx);
    }

    /** Whether any {@link VelocityConfig#wireFloorY() broadcast floor} axis is set; off without a config. */
    static boolean wireFloored(@Nullable VelocityRule rule, VelocityContext ctx) {
        VelocityConfig c = configOf(rule);
        return c != null && (c.wireFloorX(ctx) != null || c.wireFloorY(ctx) != null || c.wireFloorZ(ctx) != null);
    }

    /** The scope's velocity rule for {@code subject}, or {@code null}. */
    static @Nullable VelocityRule scoped(Entity subject) {
        Polyp polyp = Polyp.getInstance();
        return polyp.isInitialized() ? polyp.profiles().resolve(subject, MechanicsKeys.VELOCITY) : null;
    }

    /** The broadcast magnitude floor: per set axis, {@code |v|} under the floor goes out as {@code sign*floor}, 0 up. */
    static Vec wireFloor(@Nullable VelocityRule rule, VelocityContext ctx, Vec bt) {
        VelocityConfig c = configOf(rule);
        if (c == null) return bt;
        return new Vec(floorAxis(bt.x(), c.wireFloorX(ctx)), floorAxis(bt.y(), c.wireFloorY(ctx)), floorAxis(bt.z(), c.wireFloorZ(ctx)));
    }

    private static double floorAxis(double v, @Nullable Double floor) {
        if (floor == null || Math.abs(v) >= floor) return v;
        return v < 0 ? -floor : floor;
    }

    /** Per-context knobs (e.g. a ping-scaled {@code groundTicks}); use over a config lambda when only arc knobs vary. */
    static VelocityRule simulated(Function<VelocityContext, VelocityConfig> cfg) {
        return ctx -> arc(ctx, cfg.apply(ctx));
    }

    /**
     * Mixes two rules per axis: x/z from {@code horizontal}, y from {@code vertical}. A record (not a lambda) so the
     * reconstruction gates read their toggles off the {@code vertical} component (the one driving the motY sim).
     */
    record Split(VelocityRule horizontal, VelocityRule vertical) implements VelocityRule {
        @Override public Vec estimate(VelocityContext ctx) {
            Vec h = horizontal.estimate(ctx);
            return new Vec(h.x(), vertical.estimate(ctx).y(), h.z());
        }
        @Override public @Nullable VelocityConfig reconstructionConfig() { return vertical.reconstructionConfig(); }
    }

    static VelocityRule split(VelocityRule horizontal, VelocityRule vertical) {
        return new Split(horizontal, vertical);
    }

    /**
     * The server-tracked velocity fold (vanilla {@code motX/motY/motZ}): horizontal is the friction-bled sprint-jump
     * residual, not the knockback, plus the entity-push and flow residuals when enabled.
     */
    private static Vec arc(VelocityContext ctx, VelocityConfig cfg) {
        double zeroX = cfg.zeroBelowX(ctx), zeroY = cfg.zeroBelowY(ctx), zeroZ = cfg.zeroBelowZ(ctx);
        // non-players are server-simulated already
        if (ctx.entity() instanceof TrackedVelocity body) return zeroBelow(body.trackedVelocity(), zeroX, zeroY, zeroZ);
        if (!(ctx.entity() instanceof Player)) return zeroBelow(ctx.positionDelta(), zeroX, zeroY, zeroZ);
        int launchOffset = cfg.launchOffset(ctx);
        Vec hMot = MotionTracker.horizontalMot(ctx.entity(), launchOffset);
        Vec out = new Vec(hMot.x(), verticalMot(ctx, cfg, launchOffset, zeroY), hMot.z());
        if (cfg.entityPush(ctx)) {
            Vec push = MotionTracker.entityPush(ctx.entity());
            out = out.add(push.x(), 0, push.z());
        }
        if (cfg.flowPush(ctx)) {
            Vec flow = MotionTracker.flowPush(ctx.entity()); // 3D: x/z current + the Y down-term
            out = out.add(flow.x(), flow.y(), flow.z());
        }
        // wall-pinned mot reads 0 on the blocked axis (vanilla move() zeroing, measured)
        out = MotionTracker.zeroBlockedAxes(ctx.entity(), out);
        return zeroBelow(out, zeroX, zeroY, zeroZ);
    }

    private static double verticalMot(VelocityContext ctx, VelocityConfig cfg, int launchOffset, double zeroBelowY) {
        Double simY = MotionTracker.serverMotY(ctx.entity(), VelocityConfig.DEFAULT_LAUNCH_OFFSET - launchOffset, zeroBelowY > 0);
        return simY != null ? simY : reconstructedVy(ctx, cfg, launchOffset, zeroBelowY);
    }

    private static double reconstructedVy(VelocityContext ctx, VelocityConfig cfg, int launchOffset, double zeroBelowY) {
        boolean grounded = ctx.onGround(cfg.groundTicks(ctx));
        boolean launched = !grounded && ctx.launched();
        int air = grounded ? 0 : ctx.ticksInAir();
        Integer maxAir = cfg.maxAirTicks(ctx);
        if (maxAir != null) air = Math.min(air, maxAir);
        int ticks = launched ? air + launchOffset : air + 1;
        double seedY = launched ? cfg.seed(ctx) : 0;
        // the entity's OWN airborne motion, so it steps at the entity's dilated rate
        return steppedVy(ctx.entity(), TickScaler.aerodynamics(ctx.entity(), cfg.aerodynamics(ctx)),
                zeroBelowY, seedY, ticks);
    }

    private static double steppedVy(Entity entity, Aerodynamics aero, double zeroBelowY, double seedY, int ticks) {
        if (ticks <= 0) return seedY;
        Vec vel = new Vec(0, seedY, 0);
        var pos = entity.getPosition();
        var blocks = entity.getInstance();
        for (int t = 0; t < ticks; t++) {
            if (Math.abs(vel.y()) < zeroBelowY) vel = vel.withY(0);
            vel = PhysicsUtils.updateVelocity(pos, vel, blocks, aero, true, false, false, false);
        }
        return vel.y();
    }

    private static Vec zeroBelow(Vec v, double x, double y, double z) {
        return new Vec(
                Math.abs(v.x()) < x ? 0.0 : v.x(),
                Math.abs(v.y()) < y ? 0.0 : v.y(),
                Math.abs(v.z()) < z ? 0.0 : v.z());
    }
}
