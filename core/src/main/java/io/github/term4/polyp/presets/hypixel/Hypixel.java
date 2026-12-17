package io.github.term4.polyp.presets.hypixel;

import io.github.term4.polyp.MechanicsKeys;
import io.github.term4.polyp.mechanics.damage.types.burning.InFireDamage;
import io.github.term4.polyp.mechanics.damage.types.burning.BurningConfig;
import io.github.term4.polyp.mechanics.damage.DamageConfig;
import io.github.term4.polyp.api.event.attack.AttackEvent;
import io.github.term4.polyp.mechanics.attack.AttackConfig;
import io.github.term4.polyp.tracking.motion.GroundCheck;
import io.github.term4.polyp.platform.player.PacketDelay;
import io.github.term4.polyp.platform.player.PlayerConfig;
import io.github.term4.polyp.fx.FxRegistry;
import io.github.term4.polyp.MechanicsProfile;
import io.github.term4.polyp.fx.Fx;
import io.github.term4.polyp.fx.FxHandler;
import io.github.term4.polyp.presets.vanilla18.Vanilla18;

/**
 * <b>Hypixel</b> preset - the vanilla 1.8 baseline ({@link Vanilla18}) with Hypixel's velocity/damage/knockback/explosion
 * deltas and the measured BedWars fireball (in this package).
 *
 * <p>Carries mechanics only - cross-version compat and fixes install separately.
 */
public final class Hypixel {

    private Hypixel() {}

    public static MechanicsProfile profile() {
        return Vanilla18.profile().toBuilder()
                .mutate(MechanicsKeys.ATTACK, attack -> AttackConfig.builder(attack)
                        .suppressSprintResetEcho(true)
                        .deadHitTicks(AttackConfig.MODERN_DEAD_HIT_TICKS) // the user, 2026-09-29: every network, not vanilla18
                        .legacySightGate(false) // no capture shows the networks refusing a hit past a block
                        .criticalRule(AttackEvent.CriticalRule.airborne(GroundCheck.step(1, 0))) // capture 2026-12-14: walk-offs, slabs, flat jumps
                        .build())
                // captured 2026-10-01: jumps and landings go out relative, not as vanilla's teleport
                .mutate(MechanicsKeys.PLAYER, p -> PlayerConfig.builder(p)
                        .positionRelay(PlayerConfig.PositionRelay.LEGACY.withGroundSync(false))
                        .tickPing(true)
                        .packetDelay(PacketDelay.NAGLE) // capture 2026-12-16: every packet, every mode
                        .build())
                // an invisible player shows no swirl at all (Bed Wars, the user 2026-09-28); vanilla shows a rare one
                .mutate(MechanicsKeys.ATTRIBUTES, a -> a.toBuilder().swirlWhileInvisible(false).build())
                .set(MechanicsKeys.DAMAGE, Damage.config())
                .set(MechanicsKeys.KNOCKBACK, Knockback.melee())
                .set(MechanicsKeys.VELOCITY, Movement.velocity())
                .set(MechanicsKeys.EXPLOSION, Explosion.config())
                .set(MechanicsKeys.TNT, Tnt.config())
                .set(MechanicsKeys.PROJECTILES, Projectiles.config())
                .mutate(MechanicsKeys.FLUIDS, f -> f.toBuilder().bucketAimSync(true).build()) // the user, 2026-10-01
                // arrow hit-marker ding to the shooter; vanilla presets don't. No fireball launch sound on Hypixel.
                .set(MechanicsKeys.FX, fx())
                .build();
    }

    /** Hypixel's shared fx: the pearl landing is positional here, as it is in SkyWars and everywhere but BedWars. */
    public static FxRegistry fx() {
        return Fx.vanilla18()
                .register(Fx.ARROW_HIT_PLAYER, Fx.arrowHitMarker())
                .register(Fx.THROW_FIREBALL, FxHandler.NONE)
                .register(Fx.PEARL_TELEPORT, Fx.pearlTeleport());
    }

    /**
     * {@link #profile()} with the BedWars-only quirks: the game-wide pearl landing
     * ({@link Fx#pearlTeleportGameWide}), and fire that takes on contact rather than on the second felt hit.
     */
    public static MechanicsProfile bedwars() {
        return profile().toBuilder()
                .set(MechanicsKeys.FX, fx().register(Fx.PEARL_TELEPORT, Fx.pearlTeleportGameWide()))
                .mutate(MechanicsKeys.DAMAGE, damage -> DamageConfig.builder(damage)
                        .typeConfig(((BurningConfig) damage.typeConfig(InFireDamage.KEY)).toBuilder()
                                .igniteWarmupTicks(1).build())
                        .build())
                .build();
    }
}
