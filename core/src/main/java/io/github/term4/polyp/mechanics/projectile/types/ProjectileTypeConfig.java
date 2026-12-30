package io.github.term4.polyp.mechanics.projectile.types;

import io.github.term4.polyp.vri.fishing.FishingRules;
import io.github.term4.polyp.codegen.GenerateBuilder;
import io.github.term4.polyp.config.TypeConfig;
import io.github.term4.polyp.config.FieldValue;
import io.github.term4.polyp.mechanics.damage.types.DamageType;
import io.github.term4.polyp.mechanics.knockback.KnockbackConfig;
import io.github.term4.polyp.mechanics.explosion.Blast;
import io.github.term4.polyp.mechanics.projectile.ProjectileBehavior;
import io.github.term4.polyp.mechanics.projectile.ProjectileConfig;
import io.github.term4.polyp.mechanics.projectile.ProjectileConfigResolver.ProjectileContext;
import io.github.term4.polyp.mechanics.projectile.SpreadShape;
import io.github.term4.polyp.mechanics.projectile.cloud.CloudConfig;
import io.github.term4.polyp.mechanics.projectile.shootables.DrawPower;
import net.kyori.adventure.key.Key;
import net.minestom.server.collision.BoundingBox;
import net.minestom.server.coordinate.Vec;
import net.minestom.server.item.ItemStack;
import net.minestom.server.potion.CustomPotionEffect;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.function.DoubleUnaryOperator;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.function.ToDoubleFunction;
import java.util.function.ToIntFunction;

/**
 * Per-type projectile config, keyed by {@link #key()}: every value is a {@link FieldValue} resolved against a
 * {@link ProjectileContext} (constant or per-launch lambda), unset fields falling back per-type override -&gt;
 * {@link ProjectileConfig#defaults()} -&gt; the type's {@code defaultConfig()} -&gt; hard fallbacks. Launchers resolve it
 * once per launch and stamp the entity. Covers spawn/physics, hit knockback + damage, deflect, removal, behavior.
 */
@GenerateBuilder
public final class ProjectileTypeConfig extends TypeConfig<ProjectileContext, ProjectileTypeConfig> {

    /**
     * Where a hit's knockback originates (orthogonal to the {@link KnockbackConfig}'s {@code yawWeight}):
     * {@link #PROJECTILE} = origin the projectile, basis its flight (vanilla); {@link #SHOOTER} = origin the shooter,
     * basis its facing (carries the shooter as source like melee, so {@code yawWeight} picks aim vs direction).
     */
    public enum KnockbackSource { PROJECTILE, SHOOTER }

    /**
     * How a projectile responds to a hit it doesn't deal normally ({@link #selfHit}, or {@link InvulnResponse} when a hit
     * is rejected as invulnerable):
     * <ul>
     *   <li>{@link #HIT} - the normal hit (damage/KB/impact/break).</li>
     *   <li>{@link #PASS_THROUGH} - ignore the entity, keep flying unchanged (the 1.8 pearl through its thrower).</li>
     *   <li>{@link #DEFLECT} - bounce off per {@link #deflect}; no damage/KB/break.</li>
     *   <li>{@link #DESTROY} - break the projectile (impact effect fires, then removed); the vanilla throwable response.</li>
     * </ul>
     * "Bypass" (deal the hit despite invulnerability) lives on the damage type, not here.
     */
    /** {@code IMPACT}: the impact alone, no damage or knockback; removal still follows {@code removeOnEntityHit}. */
    public enum HitResponse { HIT, PASS_THROUGH, DEFLECT, DESTROY, IMPACT }

    /**
     * The {@link HitResponse} for the two invulnerability cases vanilla distinguishes: {@link #invulWindow} (i-frame window;
     * 1.8 + 26.1 arrow {@code DEFLECT}) and {@link #immune} (creative/spectator; 1.8 arrow {@code PASS_THROUGH}, 26.1 {@code DEFLECT}).
     * Creative/spectator aren't split (use a lambda if needed). Set via {@code invulnHit(...)} or {@link #of}.
     */
    public record InvulnResponse(HitResponse invulWindow, HitResponse immune) {
        /** The same response for both cases (e.g. {@code of(DESTROY)} = vanilla throwable, {@code of(DEFLECT)} = 26.1 arrow). */
        public static InvulnResponse of(HitResponse all) { return new InvulnResponse(all, all); }
    }

    /** Per-tick integration order: {@link #DRAG_AFTER_MOVE} = 1.8 (move, drag, gravity), {@link #DRAG_BEFORE_MOVE} =
     *  26.1 throwable (gravity, drag, move). 26.1 arrows kept the 1.8 order. */
    public enum PhysicsOrder { DRAG_AFTER_MOVE, DRAG_BEFORE_MOVE }

    /** Client wire the silent-flight spawn state snaps to (the sim must integrate what the client decoded):
     *  {@link #LEGACY_1_8} = 1/32 position + Via-translated velocity shorts; {@link #MODERN} = double position + LP velocity. */
    public enum WireGrid { LEGACY_1_8, MODERN }

    /**
     * Pickup geometry for a collectable projectile (arrows): collected when its {@code boxWidth x boxHeight} box
     * intersects a player's bbox inflated by {@code (inflateH, inflateV, inflateH)} (vanilla {@code grow(1, 0.5, 1)}).
     */
    public record PickupBox(double inflateH, double inflateV, double boxWidth, double boxHeight) {
        /** Vanilla 1.8 / 26.1 pickup geometry: player box inflated (1, 0.5, 1), arrow box 0.5 x 0.5. */
        public static final PickupBox VANILLA = new PickupBox(1.0, 0.5, 0.5, 0.5);
    }

    /**
     * Rod retrieve pull on the hooked entity: {@code motion += (angler - bobber) * factor}, plus
     * {@code sqrt(dist) * yBoost} on Y. {@code pullPlayers} gates player victims. {@code wireVelocity}: send the
     * pull to a hooked player - 1.8 never did (no {@code velocityChanged}; the pull lives in server-tracked motion
     * and folds into the next hit), 26.1 makes the victim's client apply it via entity event 31.
     */
    public record RodPull(double factor, double yBoost, boolean pullPlayers, boolean wireVelocity) {
        public static final RodPull VANILLA_1_8 = new RodPull(0.1, 0.08, true, false);
        /** 26.1 dropped the sqrt-distance Y boost. */
        public static final RodPull MODERN = new RodPull(0.1, 0.0, true, true);
    }

    /** Rod durability cost on retrieve: a hooked {@code entity} or dropped {@code item}, or stuck in {@code ground}. */
    public record RodDurability(int entity, int ground, int item, int fish) {
        public RodDurability(int entity, int ground) { this(entity, ground, entity); }
        public RodDurability(int entity, int ground, int item) { this(entity, ground, item, 1); }

        public static final RodDurability VANILLA_1_8 = new RodDurability(3, 2);
        public static final RodDurability MODERN = new RodDurability(5, 2, 3);
    }

    /**
     * How a {@link HitResponse#DEFLECT} transforms the velocity: scale by {@code multiplier} (negative reverses all axes),
     * then rotate the heading by {@code turn} + a random {@code [minJitter, maxJitter]} wobble (degrees). 1.8 = {@code deflect(-0.1)};
     * 26.1 = {@code deflect(-0.5, 0, -10, 10)}.
     */
    /** A thrown weapon's pull home once it has struck (Loyalty): per tick, motion {@code *= keep} then
     *  {@code += pull} toward the owner's eye, and the body rises {@code lift} of the gap.
     *  @param stuckTicks stuck longer than this counts as struck */
    public record Homing(double lift, double pull, double keep, int stuckTicks) {
        public Homing(double lift, double pull, double keep) { this(lift, pull, keep, 4); }
    }

    /** Wear on the launching item per projectile; {@code keepsLastPoint}: never breaks it, and refuses one about to (the trident). */
    public record LauncherWear(int amount, boolean keepsLastPoint) {}

    /**
     * A rocket's burn and burst, each read off the rocket stack: it bursts after {@code fuse} ticks or on a hit, and
     * every living body within {@code radius} it can see takes {@code damage} scaled by {@code falloff((radius - d) / radius)}.
     * A body it rides takes the whole {@code damage}. A block bursts it only if {@code burstsOnBlock}; else it slides on.
     *
     * @param climb set off from a block; null = it can't be
     */
    public record Rocket(ToIntFunction<ItemStack> fuse, double radius,
                         ToDoubleFunction<ItemStack> damage,
                         DoubleUnaryOperator falloff, boolean lineOfSight,
                         Predicate<ItemStack> burstsOnBlock, @Nullable Climb climb, @Nullable Boost boost) {}

    /** {@code FireworkRocketEntity.tick} on a gliding holder, each tick: {@code look * push + (look * speed - motion) * pull}. */
    public record Boost(double push, double speed, double pull) {
        public Vec of(Vec look, Vec motion) {
            return look.mul(push).add(look.mul(speed).sub(motion).mul(pull));
        }
    }

    /** {@code FireworkRocketItem.useOn}: starts {@code faceOffset} off the clicked point, rising {@code startRise}
     *  with a triangle {@code spread} sideways; each tick the sideways motion grows by {@code accel}
     *  ({@code wallAccel} after a wall) and it rises {@code rise} more. */
    public record Climb(double faceOffset, double spread, double startRise, double accel, double wallAccel, double rise) {}

    /**
     * @param reachY  how far above or below the impact a body may stand
     * @param falloff intensity for distance / radius
     * @param minTicks a timed effect this short or shorter is dropped
     */
    public record Splash(double radius, double reachY, DoubleUnaryOperator falloff, int minTicks) {
        public static final Splash VANILLA = new Splash(4.0, 2.0, f -> 1.0 - f, 20);
    }

    public record Deflect(double multiplier, double turn, double minJitter, double maxJitter) {
        /** Plain reverse + damp with no extra turn: {@code motion *= multiplier} (negative reverses). */
        public static Deflect of(double multiplier) { return new Deflect(multiplier, 0.0, 0.0, 0.0); }
    }

    public final @Nullable FieldValue<ProjectileContext, Boolean> enabled;
    public final @Nullable FieldValue<ProjectileContext, BoundingBox> boundingBox;
    public final @Nullable FieldValue<ProjectileContext, Double> gravity;
    public final @Nullable FieldValue<ProjectileContext, Double> horizontalDrag;
    public final @Nullable FieldValue<ProjectileContext, Double> verticalDrag;
    /** Per-tick drag while in water, all axes, replacing the air drags (1.8/26.1: arrow {@code 0.6}, others {@code 0.8}); {@code 1} = unchanged. */
    public final @Nullable FieldValue<ProjectileContext, Double> waterDrag;
    /** Water-current impulse per tick along the flow (vanilla {@code 0.014}); {@code 0} = off. */
    public final @Nullable FieldValue<ProjectileContext, Double> waterPush;
    /** How water is sensed ({@link WaterModel}): 1.8's inset box (inverts on short entities - detection
     *  flickers with height, vanilla-exact) vs 26.1's fluid-height sampling (no flicker, height-scaled flow). */
    public final @Nullable FieldValue<ProjectileContext, WaterModel> waterModel;

    /** 1.8 {@code Entity.W()} inset-box sensing vs 26.1 {@code EntityFluidInteraction} height sampling. */
    public enum WaterModel { LEGACY, MODERN }

    /** 1.8 {@code rayTraceBlocks} parity: blocks with collision taller than 1 (fences, walls, gates) ray as their
     *  SELECTION box - the connection envelope at height 1.0 - so projectiles fly over the 1.0-1.5 band and die on
     *  envelope corners the exact shapes let through. {@code false} (default) = exact collision shapes (modern). */
    public final @Nullable FieldValue<ProjectileContext, Boolean> legacyBlockRay;

    /** A body the projectile passes through takes the place of the tick's block hit, so it flies through the wall
     *  behind them (1.8 {@code EntityArrow}). {@code false} (default) = it still strikes the block. */
    public final @Nullable FieldValue<ProjectileContext, Boolean> passedBodySkipsBlocks;

    /** Forward spawn offset along the shooter's look direction (blocks). */
    public final @Nullable FieldValue<ProjectileContext, Double> spawnOffsetForward;
    /** Vertical spawn offset from the shooter's eye height (blocks). */
    public final @Nullable FieldValue<ProjectileContext, Double> spawnOffsetVertical;
    /** Sideways spawn offset perpendicular to the look (vanilla 1.8 throwing-hand shift, {@code 0.16}; 26.1: 0). */
    public final @Nullable FieldValue<ProjectileContext, Double> spawnOffsetSideways;
    public final @Nullable FieldValue<ProjectileContext, Double> speed;
    /** Degrees added to the aim pitch for the launch heading only (vanilla {@code shootFromRotation} shape - the horizontal keeps the un-offset pitch). Splash potion / XP bottle {@code -20}; {@code 0} = straight aim. */
    public final @Nullable FieldValue<ProjectileContext, Double> launchPitchOffset;
    /** Scale of {@code spreadShape} on each axis of the normalized launch direction. */
    public final @Nullable FieldValue<ProjectileContext, Double> spread;
    public final @Nullable FieldValue<ProjectileContext, SpreadShape> spreadShape;
    /** Constant added to EVERY launch-direction axis pre-scale - the vanilla spread term with the gaussian pinned
     *  to {@code +1} (MineMen arrows: {@code 0.0075}, deterministic). {@code 0} = off. */
    public final @Nullable FieldValue<ProjectileContext, Double> spreadBias;
    /** Fraction of the shooter's horizontal velocity (x/z) folded into the launch velocity. {@code 0} = none (1.8), {@code 1} = full (26.1). */
    public final @Nullable FieldValue<ProjectileContext, Double> momentumHorizontal;
    /** Fraction of the shooter's vertical velocity (y) folded in. {@code 0} = none (1.8); 26.1 folds it only when airborne (a lambda). */
    public final @Nullable FieldValue<ProjectileContext, Double> momentumVertical;
    public final @Nullable FieldValue<ProjectileContext, Integer> shooterImmunityTicks;
    /** A kept shot (Infinity, creative) still lands a collectable arrow. Vanilla: creative-only pickup. */
    public final @Nullable FieldValue<ProjectileContext, Boolean> infinityPickup;
    /** Ticks a stuck projectile lasts before it despawns; vanilla 1200, and the 1.8 client despawns its copy at exactly that. */
    public final @Nullable FieldValue<ProjectileContext, Integer> stuckDespawnTicks;
    /** Entity-hit margin: the target's bbox grows by this each side for the hit ray-test (vanilla {@code 0.3}). */
    public final @Nullable FieldValue<ProjectileContext, Double> entityHitGrow;
    /**
     * Whether {@link #entityHitGrow} ramps in over the first ticks of flight instead of applying whole. 26.1
     * grows it from nothing to the full margin between tick 2 and tick 8 ({@code ProjectileUtil.computeMargin}:
     * {@code clamp((tickCount - 2) / 20, 0, 0.3)}), which is vanilla's own guard against a shot hitting something
     * it spawned next to. 1.8 has no ramp - the margin is flat from the first tick. Default {@code true} = 26.1.
     */
    public final @Nullable FieldValue<ProjectileContext, Boolean> entityHitGrowRamp;
    /** What the projectile does when it hits its own shooter ({@link HitResponse}; default {@code HIT} = vanilla). */
    public final @Nullable FieldValue<ProjectileContext, HitResponse> selfHit;
    /** What the projectile does when it hits any other entity (default {@code HIT}); {@code DESTROY} = a pure impact trigger, no hit damage/KB (MineMen fireball). */
    public final @Nullable FieldValue<ProjectileContext, HitResponse> entityHit;
    /** Per-tick movement packets to viewers; {@code false} (default) = silent between position syncs, clients predict
     *  from the spawn velocity. The vanilla tracker sends projectiles neither - only the {@code syncInterval}/{@code velocitySyncInterval} corrections. */
    public final @Nullable FieldValue<ProjectileContext, Boolean> broadcastMovement;
    /** Position-correction interval (ticks): {@code <= 0} = never (fully client-predicted, event-driven broadcasts only). */
    public final @Nullable FieldValue<ProjectileContext, Integer> syncInterval;
    /** In-flight velocity broadcast interval (ticks): {@code <= 0} = never (vanilla arrow, the edge-slide fix), {@code N} = every N ticks. */
    public final @Nullable FieldValue<ProjectileContext, Integer> velocitySyncInterval;
    /** When drag + gravity apply relative to the move ({@link PhysicsOrder}): 1.8 = {@code DRAG_AFTER_MOVE}, 26.1 = {@code DRAG_BEFORE_MOVE}. */
    public final @Nullable FieldValue<ProjectileContext, PhysicsOrder> physicsOrder;
    /** Client wire the silent-flight spawn state snaps to ({@link WireGrid}); default {@code LEGACY_1_8}. */
    public final @Nullable FieldValue<ProjectileContext, WireGrid> wireGrid;
    /** Snap the spawn state onto the {@link WireGrid} so the server sim runs in lockstep with the predicting client;
     *  unset = only when there is no per-tick velocity sync. {@code true} forces it on a tracker wire (fishing bobber). */
    public final @Nullable FieldValue<ProjectileContext, Boolean> wireLockstep;
    /** Shooter immunity model: {@code false} (1.8) = fixed {@link #shooterImmunityTicks}; {@code true} (26.1) = until the projectile leaves the shooter's box. */
    public final @Nullable FieldValue<ProjectileContext, Boolean> leftOwnerImmunity;
    /** Gone once above or below the world's height: a 1.8 fireball must stand in a loaded block; 26.1 checks the column only. */
    public final @Nullable FieldValue<ProjectileContext, Boolean> despawnsOutsideHeight;
    /** Gone this many ticks after its shooter dies, at once if the shooter leaves: a 1.8 fireball goes with the
     *  corpse at 20; below 0 outlives it, as 26.1 (a removed owner resolves to nothing). */
    public final @Nullable FieldValue<ProjectileContext, Integer> shooterDeathDespawnTicks;
    /** Distance a stuck projectile is pulled back along its flight dir so the tip pokes out of the block face (vanilla {@code 0.05}). */
    public final @Nullable FieldValue<ProjectileContext, Double> stickPullback;
    /** Pickup cooldown (ticks) after a collectable projectile sticks (vanilla arrow {@code shake} = {@code 7}); arrow-only. */
    public final @Nullable FieldValue<ProjectileContext, Integer> shakeTicks;
    /** Explosion power on detonation; vanilla ghast fireball {@code 1.0}, Hypixel {@code 2.0}, wind charge {@code 1.2}. */
    public final @Nullable FieldValue<ProjectileContext, Double> explosionPower;
    /** Moving ticks a fireball coasts at its launch speed before igniting; {@code 0} (default) = propel at once. Fireball-only. */
    public final @Nullable FieldValue<ProjectileContext, Integer> coastTicks;
    /** Speed a fireball snaps to when the {@link #coastTicks} coast ends; {@code 0} = none. Fireball-only. */
    public final @Nullable FieldValue<ProjectileContext, Double> cruiseSpeed;
    /** Fly the first step in the launch tick, as 1.8 does with a use it drains before the entity update (default);
     *  {@code false} = the first move lands the tick after the spawn packet, as a MineMen fireball's does. */
    public final @Nullable FieldValue<ProjectileContext, Boolean> launchTickStep;
    /** Full-draw crit chance the bow rolls ({@code [0,1]}); vanilla {@code 1.0} = always. Arrow-launcher knob. */
    public final @Nullable FieldValue<ProjectileContext, Double> critChance;
    /** Fall damage dealt to a player shooter when the ender pearl lands (vanilla {@code 5}); {@code 0} = none. Ender-pearl only. */
    public final @Nullable FieldValue<ProjectileContext, Double> teleportDamage;
    /** The damage type that cost is billed as: 1.8 bills fall, 26.1 its own {@code ender_pearl}. Default 26.1. */
    public final @Nullable FieldValue<ProjectileContext, DamageType> teleportDamageType;
    /** Whether the teleport ejects a riding thrower first (1.8 {@code mountEntity(null)}); 26.1 does not. Default {@code false}. */
    public final @Nullable FieldValue<ProjectileContext, Boolean> teleportDismounts;
    /** Pluggable {@link ProjectileBehavior} layered over the built-in effects (no subclassing); on fireball/pearl it
     *  OWNS the impact effect. Default {@link ProjectileBehavior#NONE}. */
    public final @Nullable FieldValue<ProjectileContext, ProjectileBehavior> behavior;
    /** Whether it may hit the context's target; a null answer keeps the defaults (live bodies, primed TNT), a true
     *  one admits even what they refuse, such as dropped items. */
    public final @Nullable FieldValue<ProjectileContext, Boolean> hits;
    /** What an exploding projectile's blast decides over the scope's explosion config; unset = the type's own. */
    public final @Nullable FieldValue<ProjectileContext, Blast> blast;
    /** Splash-potion particle palette for MODERN viewers: {@code true} = the 1.8 liquid colors, {@code false} (default) = modern. Legacy viewers always get the raw 1.8 potion value (their client picks its own colors). */
    public final @Nullable FieldValue<ProjectileContext, Boolean> legacyPotionColors;
    /** 26.1 splash semantics (box-distance intensity, 2007 for instants); {@code false} (default) = the 1.8 model. Splash-potion only. */
    public final @Nullable FieldValue<ProjectileContext, Boolean> modernSplash;
    /** Fireball thrust along its heading each tick, independent of the launch speed; unset 0.1 (terminal ~1.9 under 0.95 drag). */
    public final @Nullable FieldValue<ProjectileContext, Double> propulsion;
    /** Ticks a resting bobber lasts on the ground, 0 forever; unset 1200 on 26, forever on 1.8 (its counter is dead code). */
    public final @Nullable FieldValue<ProjectileContext, Integer> groundLife;
    /** Whether a landed hit runs the victim's armor on-hurt enchants (Thorns) against the shooter; unset false. */
    public final @Nullable FieldValue<ProjectileContext, Boolean> postAttack;
    /** A bobber's catch loop; unset, it catches nothing. */
    public final @Nullable FieldValue<ProjectileContext, FishingRules> fishing;
    /** Splash-potion reach; unset {@link Splash#VANILLA}, both eras. */
    public final @Nullable FieldValue<ProjectileContext, Splash> splash;
    /** Retrieve pull on the hooked entity ({@link RodPull}), resolved per hooked target; default 1.8. Fishing-bobber only. */
    public final @Nullable FieldValue<ProjectileContext, RodPull> rodPull;
    /** Rod durability cost on retrieve ({@link RodDurability}); default 1.8 (3 entity / 2 ground). Fishing-bobber only. */
    public final @Nullable FieldValue<ProjectileContext, RodDurability> rodDurability;
    /** Distance from the angler past which the bobber discards (vanilla 32). Fishing-bobber only. */
    public final @Nullable FieldValue<ProjectileContext, Double> lineSnapDistance;
    /** Publish the hooked entity on the bobber metadata - the modern glued-bobber visual (26.1 {@code true}). A 1.8
     *  server through Via never emits it; {@code false} = the authentic vanilla18 look, hook mechanics unchanged
     *  (the pin position IS the 1.8 visual). Fishing-bobber only. */
    public final @Nullable FieldValue<ProjectileContext, Boolean> hookedMetadata;
    /** Halt + zero the bobber on the hook tick. Default follows the physics order: 26.1 {@code true} (FLYING ->
     *  HOOKED_IN_ENTITY zeroes deltaMovement), 1.8 {@code false} (the hook tick's move completes THROUGH the victim,
     *  the pin starts next tick). mmc18 opts in. Fishing-bobber only. */
    public final @Nullable FieldValue<ProjectileContext, Boolean> hookHalt;
    /** Whether the bobber senses water at all ({@code false} = neither vanilla nor MineMen; thin-water
     *  punch-through is plain 1.8 momentum). Default on. */
    public final @Nullable FieldValue<ProjectileContext, Boolean> hookWater;

    /** Freeze the bobber INTO the block it hits (arrow-like) instead of the vanilla slide/damp (1.8 ray-holds + damps
     *  down the face, 26.1 stops dead + falls). Default {@code false}. Fishing-bobber only. */
    public final @Nullable FieldValue<ProjectileContext, Boolean> hookStick;
    public final @Nullable FieldValue<ProjectileContext, KnockbackConfig> knockback;
    public final @Nullable FieldValue<ProjectileContext, KnockbackSource> knockbackSource;
    public final @Nullable FieldValue<ProjectileContext, Double> damage;
    public final @Nullable FieldValue<ProjectileContext, DamageType> damageType;
    public final @Nullable FieldValue<ProjectileContext, Boolean> removeOnEntityHit;
    public final @Nullable FieldValue<ProjectileContext, Boolean> removeOnBlockHit;
    /** Whether it lights the TNT it hits while on fire, where {@code VriConfig.tntIgnite} is on: 1.8 only arrows, modern anything. */
    public final @Nullable FieldValue<ProjectileContext, Boolean> lightsTnt;
    /** Whether a damaging arrow adds the cosmetic stuck-in-body count (vanilla {@code true}); arrow-only. */
    public final @Nullable FieldValue<ProjectileContext, Boolean> stuckInBody;
    /** Bow draw curve for this type ({@link DrawPower});
     *  default vanilla. Resolved per shot, so a scope can drop the charge-up without a different bow. */
    public final @Nullable FieldValue<ProjectileContext, DrawPower> drawPower;
    /** A release below this fires nothing; vanilla {@code 0.1}. */
    public final @Nullable FieldValue<ProjectileContext, Double> minDrawPower;
    /** Whether a critical arrow rolls its bonus damage; {@code null} = follow the arrow (vanilla). Arrow-only,
     *  and deliberately independent of {@link #critParticles}: hypixel/scrims bridge drop the roll. */
    public final @Nullable FieldValue<ProjectileContext, Boolean> critDamage;
    /** Whether the arrow carries the critical flag clients render as a particle trail; {@code null} = follow the
     *  arrow. Set it {@code true} with {@link #critDamage} off for scrims' cosmetic-only crits. */
    public final @Nullable FieldValue<ProjectileContext, Boolean> critParticles;
    /** Response for a hit the target rejects as invulnerable ({@link InvulnResponse}). 1.8 arrow = {@code invulnHit(DEFLECT, PASS_THROUGH)}; throwables {@code invulnHit(DESTROY)} (default). */
    public final @Nullable FieldValue<ProjectileContext, InvulnResponse> invulnHit;
    /**
     * Whether a rejected hit may visibly bounce off a PLAYER. A 1.8 shooter's client hides or bounces the arrow
     * itself, so a server-side deflect desyncs it; unset leaves that to the shooter's client version.
     */
    public final @Nullable FieldValue<ProjectileContext, Boolean> bounceOffPlayers;
    /** Added to an arrow's damage for its launcher's Power; unset = vanilla {@code 0.5 × level + 0.5}. */
    public final @Nullable FieldValue<ProjectileContext, Double> powerBonus;
    /** Damage is {@code ceil(speed × damage)}; unset = the entity's own (arrows and ice balls scale). */
    public final @Nullable FieldValue<ProjectileContext, Boolean> damageScalesWithSpeed;
    /** Burn a flaming projectile sets on what it hits; unset = 100, Flame's 5 seconds. */
    public final @Nullable FieldValue<ProjectileContext, Integer> burnTicks;
    /** How a {@link HitResponse#DEFLECT} transforms the velocity ({@link Deflect}). 1.8 = {@code deflect(-0.1)}, 26.1 = {@code deflect(-0.5, 0, -10, 10)}. Default {@code deflect(-0.1)}. */
    public final @Nullable FieldValue<ProjectileContext, Deflect> deflect;
    /** Pickup geometry (collectable projectiles only, e.g. arrows); default {@link PickupBox#VANILLA}. */
    public final @Nullable FieldValue<ProjectileContext, PickupBox> pickupBox;
    /** Effects a living body takes from a landed hit, besides the item's own (a spectral arrow's Glowing); unscaled. */
    public final @Nullable FieldValue<ProjectileContext, List<CustomPotionEffect>> hitEffects;
    /** Per-axis motion scale after a landed hit when the projectile isn't removed (a trident's recoil). */
    public final @Nullable FieldValue<ProjectileContext, Vec> hitRecoil;
    public final @Nullable FieldValue<ProjectileContext, Rocket> rocket;
    public final @Nullable FieldValue<ProjectileContext, LauncherWear> launcherWear;
    /** The cloud a lingering potion leaves. */
    public final @Nullable FieldValue<ProjectileContext, CloudConfig> cloud;
    /** Return to the shooter after a hit; {@code null} = stays (trident only). */
    public final @Nullable FieldValue<ProjectileContext, Homing> homing;

    ProjectileTypeConfig(Builder b) {
        super(b.key, b.subConfig);
        enabled = b.enabled;
        boundingBox = b.boundingBox;
        gravity = b.gravity;
        horizontalDrag = b.horizontalDrag;
        verticalDrag = b.verticalDrag;
        waterDrag = b.waterDrag;
        waterPush = b.waterPush;
        waterModel = b.waterModel;
        legacyBlockRay = b.legacyBlockRay;
        passedBodySkipsBlocks = b.passedBodySkipsBlocks;
        spawnOffsetForward = b.spawnOffsetForward;
        spawnOffsetVertical = b.spawnOffsetVertical;
        spawnOffsetSideways = b.spawnOffsetSideways;
        speed = b.speed;
        launchPitchOffset = b.launchPitchOffset;
        spread = b.spread;
        spreadShape = b.spreadShape;
        spreadBias = b.spreadBias;
        momentumHorizontal = b.momentumHorizontal;
        momentumVertical = b.momentumVertical;
        shooterImmunityTicks = b.shooterImmunityTicks;
        entityHitGrow = b.entityHitGrow;
        entityHitGrowRamp = b.entityHitGrowRamp;
        teleportDamageType = b.teleportDamageType;
        teleportDismounts = b.teleportDismounts;
        selfHit = b.selfHit;
        entityHit = b.entityHit;
        broadcastMovement = b.broadcastMovement;
        syncInterval = b.syncInterval;
        velocitySyncInterval = b.velocitySyncInterval;
        physicsOrder = b.physicsOrder;
        wireGrid = b.wireGrid;
        wireLockstep = b.wireLockstep;
        leftOwnerImmunity = b.leftOwnerImmunity;
        despawnsOutsideHeight = b.despawnsOutsideHeight;
        shooterDeathDespawnTicks = b.shooterDeathDespawnTicks;
        stickPullback = b.stickPullback;
        shakeTicks = b.shakeTicks;
        explosionPower = b.explosionPower;
        coastTicks = b.coastTicks;
        cruiseSpeed = b.cruiseSpeed;
        launchTickStep = b.launchTickStep;
        critChance = b.critChance;
        teleportDamage = b.teleportDamage;
        behavior = b.behavior;
        hits = b.hits;
        blast = b.blast;
        splash = b.splash;
        propulsion = b.propulsion;
        groundLife = b.groundLife;
        postAttack = b.postAttack;
        fishing = b.fishing;
        legacyPotionColors = b.legacyPotionColors;
        modernSplash = b.modernSplash;
        rodPull = b.rodPull;
        rodDurability = b.rodDurability;
        lineSnapDistance = b.lineSnapDistance;
        hookedMetadata = b.hookedMetadata;
        hookHalt = b.hookHalt;
        hookWater = b.hookWater;
        hookStick = b.hookStick;
        knockback = b.knockback;
        knockbackSource = b.knockbackSource;
        damage = b.damage;
        damageType = b.damageType;
        removeOnEntityHit = b.removeOnEntityHit;
        removeOnBlockHit = b.removeOnBlockHit;
        lightsTnt = b.lightsTnt;
        stuckInBody = b.stuckInBody;
        drawPower = b.drawPower;
        minDrawPower = b.minDrawPower;
        critDamage = b.critDamage;
        critParticles = b.critParticles;
        infinityPickup = b.infinityPickup;
        stuckDespawnTicks = b.stuckDespawnTicks;
        invulnHit = b.invulnHit;
        bounceOffPlayers = b.bounceOffPlayers;
        powerBonus = b.powerBonus;
        damageScalesWithSpeed = b.damageScalesWithSpeed;
        burnTicks = b.burnTicks;
        deflect = b.deflect;
        pickupBox = b.pickupBox;
        hitEffects = b.hitEffects;
        hitRecoil = b.hitRecoil;
        homing = b.homing;
        rocket = b.rocket;
        launcherWear = b.launcherWear;
        cloud = b.cloud;
    }

    /** Merges this config over {@code base}: this config's set fields win, unset fields fall back per resolution. */
    public ProjectileTypeConfig fromBase(ProjectileTypeConfig base) {
        Builder b = new Builder(key() != null ? key() : base.key());
        b.subConfig = subConfig != null ? subConfig : base.subConfig;
        b.mergeKnobs(this, base);
        return b.build();
    }

    /**
     * Builder for the generic (key-less) default config - the base every type in a {@link ProjectileConfig}
     * inherits unless it overrides a knob. Presets define their projectile baseline here.
     */
    public static Builder builder() { return new Builder((Key) null); }
    public static Builder builder(Key key) { return new Builder(key); }
    /** Builder seeded from {@code base}'s fields, e.g. {@code builder(Projectiles.defaults()).damage(5.0)}. */
    public static Builder builder(ProjectileTypeConfig base) { return new Builder(base); }
    /** A builder pre-filled with this config's fields. */
    public Builder toBuilder() { return new Builder(this); }

    /** Builder. Each knob takes a constant or a {@link ProjectileContext} lambda (per-launch). */
    public static final class Builder extends ProjectileTypeConfigBuilderBase<Builder> {

        @Override protected Builder self() { return this; }

        private Key key;
        private Function<ProjectileContext, ProjectileTypeConfig> subConfig;

        Builder(Key key) { this.key = key; }

        Builder(ProjectileTypeConfig c) {
            super(c);
            key = c.key();
            subConfig = c.subConfig;
        }

        public Builder key(Key k) { this.key = k; return this; }
        public Builder boundingBox(double width, double height, double depth) { boundingBox = FieldValue.constant(new BoundingBox(width, height, depth)); return this; }
        /** Sets all three spawn offsets at once: {@code forward} along the look, {@code vertical} from the eye, {@code sideways} perpendicular. */
        public Builder spawnOffset(double forward, double vertical, double sideways) {
            spawnOffsetForward = FieldValue.constant(forward);
            spawnOffsetVertical = FieldValue.constant(vertical);
            spawnOffsetSideways = FieldValue.constant(sideways);
            return this;
        }
        /** Sets both shooter-momentum scales at once (fraction of the shooter's client motion folded in: x/z, y). */
        public Builder momentum(double horizontal, double vertical) { momentumHorizontal = FieldValue.constant(horizontal); momentumVertical = FieldValue.constant(vertical); return this; }
        /** Rejected-hit response, same for the invul window and an immune target; e.g. {@code invulnHit(DESTROY)} (throwable). */
        public Builder invulnHit(HitResponse all) { invulnHit = FieldValue.constant(InvulnResponse.of(all)); return this; }
        /** Rejected-hit response split: invul window vs immune (creative/spectator); e.g. 1.8 arrow {@code invulnHit(DEFLECT, PASS_THROUGH)}. */
        public Builder invulnHit(HitResponse invulWindow, HitResponse immune) { invulnHit = FieldValue.constant(new InvulnResponse(invulWindow, immune)); return this; }
        /** A {@code DEFLECT} that just scales velocity by {@code multiplier} (negative reverses; vanilla 1.8 = {@code deflect(-0.1)}). */
        public Builder deflect(double multiplier) { deflect = FieldValue.constant(Deflect.of(multiplier)); return this; }
        /** A {@code DEFLECT} scaling velocity by {@code multiplier} + rotating the heading by {@code turn} +- a random {@code [min,max]} wobble (26.1 = {@code deflect(-0.5, 0, -10, 10)}). */
        public Builder deflect(double multiplier, double turn, double min, double max) { deflect = FieldValue.constant(new Deflect(multiplier, turn, min, max)); return this; }
        public Builder subConfig(Function<ProjectileContext, ProjectileTypeConfig> fn) { subConfig = fn; return this; }

        public ProjectileTypeConfig build() { return new ProjectileTypeConfig(this); }
    }
}
