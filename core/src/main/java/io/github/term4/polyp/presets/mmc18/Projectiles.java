package io.github.term4.polyp.presets.mmc18;

import io.github.term4.polyp.mechanics.projectile.shootables.Shootable;
import net.kyori.adventure.key.Key;

import io.github.term4.polyp.mechanics.projectile.ProjectileBehavior;
import io.github.term4.polyp.mechanics.projectile.PearlLanding;
import io.github.term4.polyp.mechanics.projectile.PearlLanding.WallSpot;
import io.github.term4.polyp.mechanics.projectile.ProjectileConfig;
import io.github.term4.polyp.mechanics.projectile.types.Arrow;
import io.github.term4.polyp.mechanics.projectile.types.Egg;
import io.github.term4.polyp.mechanics.projectile.types.Fireball;
import io.github.term4.polyp.mechanics.projectile.types.FishingBobber;
import io.github.term4.polyp.mechanics.projectile.types.Pearl;
import io.github.term4.polyp.mechanics.projectile.types.ProjectileTypeConfig;
import io.github.term4.polyp.mechanics.projectile.types.Snowball;
import io.github.term4.polyp.mechanics.projectile.types.SplashPotion;
import io.github.term4.polyp.presets.vanilla18.Vanilla18;

import java.util.List;

/**
 * mmc18 projectiles: the 1.8 baseline plus the minemen fireball (FIRE_CHARGE, self-propelled, no gravity, power 2),
 * the silent-wire splash, and the pseudo-hook rod ({@link PseudoHook}).
 * Fireball flight measured from the 2026-07-01 MineMen flight logs (fireball_flight.py): spawn at the shot eye, first tick
 * moves {@link #LAUNCH}, then the velocity snaps to {@link #CRUISE} and rides the vanilla propulsion curve
 * ((v+0.1)&middot;0.95 -&gt; 1.0884...). A direct hit is the vanilla 6.0 CONTACT hit with the mmc18 hurt-KB away from the fireball;
 * the same-tick splash then lands in the contact's i-frame window (FBF's &times;0.05 damage = blocked, normal-mode falloff =
 * overdamage remainder + push).
 */
public final class Projectiles {

    /** The stamp a fire charge carries to throw as this fireball wherever it is used. */
    public static final Key FIREBALL = Key.key("mmc18:fireball");

    private Projectiles() {}

    private static final Shootable PSEUDO_HOOKS = new PseudoHook.Installer();

    // measured: wire launch 0.5645 x drag = 0.5363 first-tick move; cruise 1.0457 b/t from tick 2
    private static final double LAUNCH = 0.5645 * 0.95;
    private static final double CRUISE = 1.0457;
    // measured radius; vanilla ghast = 1
    private static final double POWER = 2.0;
    // vanilla EntityLargeFireball 6.0, unchanged in the FBF captures
    private static final double CONTACT_DAMAGE = 6.0;

    // minemen pearl, capture-fitted
    private static final ProjectileBehavior PEARL_TELEPORT = new PearlLanding(PearlLanding.FloorSpot.PRE_MOVE,
            List.of(WallSpot.STANDOFF, WallSpot.FREE_AXIS, WallSpot.PRE_MOVE, WallSpot.HISTORY),
            1.0, PearlLanding.BodyHeight.TARGET_FEET,
            PearlLanding.Standoff.FACE, PearlLanding.Sides.BOTH, 0);

    public static ProjectileConfig config() {
        ProjectileConfig base = Vanilla18.projectiles();
        ProjectileTypeConfig fireball = ProjectileTypeConfig.builder(Fireball.KEY)
                .boundingBox(1, 1, 1)
                .gravity(0.0).horizontalDrag(0.95).verticalDrag(0.95)
                .speed(LAUNCH).coastTicks(1).cruiseSpeed(CRUISE).spread(0.0) // coast one tick at launch, then ignite to cruise
                // captured (mmcfbupimpact): the first move lands a tick after the spawn packet, so a blast comes at
                // 1, 2, 3 ticks for 0.04, 0.56, 1.61 blocks; a vanilla item flies its first step in the use tick
                .launchTickStep(false)
                .spawnOffsetForward(0.0).spawnOffsetVertical(0.0).spawnOffsetSideways(0.0)
                .leftOwnerImmunity(true)
                // captured wire (mmcfbdflct1 + 3 older sessions, 139 fireballs): absolute teleports on the
                // vanilla 10-tick tracker cadence and NEVER an entity_velocity - the 1.8 tracker only sends
                // velocity when velocityChanged, which a fireball never sets
                .syncInterval(10).velocitySyncInterval(0)
                // no velocity wire would put this in lockstep, which truncates the spawn onto the 1/32 grid: the blast
                // then lands 0.026 low and off-axis by the x/z remainder, so the boost read 1.667-1.674 by standing
                // spot instead of the captured 1.6655. The blast is server-authoritative; the wire quantizes itself
                .wireLockstep(false)
                .removeOnEntityHit(true).removeOnBlockHit(true)
                .selfHit(ProjectileTypeConfig.HitResponse.PASS_THROUGH) // your own fireball never hits you; a deflect reassigns ownership
                .shooterDeathDespawnTicks(-1) // outlives its thrower
                .damage(CONTACT_DAMAGE)
                .knockback(Knockback.explosionHurt())
                .knockbackSource(ProjectileTypeConfig.KnockbackSource.PROJECTILE)
                .explosionPower(POWER)
                .invulnHit(ProjectileTypeConfig.HitResponse.DESTROY)
                .build(); // no behavior: the bare fireball detonates same-tick at its pre-move centre
        // capture 2026-07-06: 0.55 (not 0.5), no spread, silent flight (spawn + velocity dup only)
        ProjectileTypeConfig splash = ProjectileTypeConfig.builder(base.typeConfig(SplashPotion.KEY))
                .speed(0.55).spread(0.0)
                .syncInterval(0).velocitySyncInterval(0)
                .build();
        // rod: fully client-predicted silent wire (lockstep spawn on the 1.8 grid).
        // capture 2026-07-28: CONSTANT 1.5*1.0075, direction exact, zero spread (9 identical axis casts, wire
        // 12090 = 1.51125; the 07-06 gaussian read was sample noise)
        ProjectileTypeConfig bobber = ProjectileTypeConfig.builder(base.typeConfig(FishingBobber.KEY))
                .speed(1.51125)
                .spread(0.0)
                .syncInterval(0).velocitySyncInterval(0)
                .behavior(ctx -> new PseudoHook())
                .hookHalt(true) // the glued flash needs the same-tick halt + pin on the silent wire
                .knockback(Knockback.rod())
                // SHOOTER-relative like vanilla (1.8 EntityLiving.damageEntity reads the indirect source = the angler)
                .knockbackSource(ProjectileTypeConfig.KnockbackSource.SHOOTER)
                .rodPull(new ProjectileTypeConfig.RodPull(0.1, 0.08, false, false))
                .build();
        ProjectileTypeConfig snowball = thrown(ProjectileTypeConfig.builder(Snowball.KEY));
        ProjectileTypeConfig egg = thrown(ProjectileTypeConfig.builder(Egg.KEY));
        ProjectileTypeConfig pearl = thrown(ProjectileTypeConfig.builder(base.typeConfig(Pearl.KEY))
                .behavior(PEARL_TELEPORT));
        // capture 2026-07-28 (78 arrows): deterministic - the vanilla spread gaussian pinned to +1 (dir += 0.0075
        // per axis pre-scale; 3 consecutive same-aim shots byte-identical, straight-up = (+179, 24179, +179) wire)
        ProjectileTypeConfig arrow = ProjectileTypeConfig.builder(base.typeConfig(Arrow.KEY))
                .spread(0.0).spreadBias(0.0075)
                .passedBodySkipsBlocks(false) // unmeasured
                .knockback(Knockback.arrow()).build();
        return ProjectileConfig.builder(base)
                // no per-type floor: the minemen broadcast vy floor rides the profile's VELOCITY member
                .typeConfigs(fireball, splash, bobber, snowball, egg, pearl, arrow)
                .variant(FIREBALL, fireball)
                .shootables(PSEUDO_HOOKS)
                .useItemAimSync(true) // MineMen launches on the CLICK-time aim (in-game: flick-throws never desync)
                .build();
    }

    // capture 2026-07-06: vanilla launch/flight, zero spread (the wire motY floor is the config-wide default above)
    private static ProjectileTypeConfig thrown(ProjectileTypeConfig.Builder builder) {
        return builder.spread(0.0).knockback(Knockback.projectile()).build();
    }
}
