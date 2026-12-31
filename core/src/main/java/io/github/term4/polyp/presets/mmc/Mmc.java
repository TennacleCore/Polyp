package io.github.term4.polyp.presets.mmc;

import io.github.term4.polyp.MechanicsKeys;
import io.github.term4.polyp.MechanicsProfile;
import io.github.term4.polyp.api.event.attack.AttackEvent;
import io.github.term4.polyp.mechanics.attack.AttackConfig;
import io.github.term4.polyp.mechanics.attack.SwingStrikeConfig;
import io.github.term4.polyp.mechanics.blocking.BlockPush;
import io.github.term4.polyp.mechanics.blocking.BlockingConfig;
import io.github.term4.polyp.mechanics.blocking.BlockingTypeConfig;
import io.github.term4.polyp.mechanics.knockback.KnockbackConfig;
import io.github.term4.polyp.mechanics.knockback.sync.Horizon;
import io.github.term4.polyp.mechanics.knockback.sync.Landing;
import io.github.term4.polyp.mechanics.knockback.sync.Latency;
import io.github.term4.polyp.mechanics.projectile.PearlLanding;
import io.github.term4.polyp.mechanics.projectile.PearlLanding.WallSpot;
import io.github.term4.polyp.mechanics.projectile.ProjectileConfig;
import io.github.term4.polyp.mechanics.projectile.types.FireworkRocket;
import io.github.term4.polyp.mechanics.projectile.types.Pearl;
import io.github.term4.polyp.mechanics.projectile.types.ProjectileTypeConfig;
import io.github.term4.polyp.platform.player.InputOrder;
import io.github.term4.polyp.platform.player.PlayerConfig;
import io.github.term4.polyp.tracking.motion.FallCheck;
import io.github.term4.polyp.presets.vanilla.Projectiles;
import io.github.term4.polyp.presets.vanilla.Vanilla;
import net.minestom.server.network.packet.client.play.ClientAttackPacket;
import net.minestom.server.world.Difficulty;

import java.util.List;

/**
 * <b>MineMen modern</b> preset: its 1.21.11 servers as captured 2026-12-29/30, the {@link Vanilla} baseline with
 * MineMen's knockback sync, attacks handled on arrival, shield stun, fast crystals, crits on the client's fall, its
 * pearl landings and fixed rocket burns. Ground hits, the airborne arc and totems matched vanilla in the captures.
 */
public final class Mmc {

    private Mmc() {}

    public static MechanicsProfile profile() {
        return Vanilla.profile().toBuilder()
                .set(MechanicsKeys.DIFFICULTY, Difficulty.HARD) // on the wire, and 105/105 crystal hits
                .mutate(MechanicsKeys.KNOCKBACK, kb -> KnockbackConfig.builder(kb)
                        // a hit goes grounded when the server's arc lands within floor(RTT / 50 ms) ticks; keep-alives
                        // ruled out, the pong source is a guess (a held pong got the account banned)
                        .syncLatency(Latency.tickPing(Latency.Stat.MEAN, 20))
                        .syncHorizon(new Horizon(1.0, 0.0, Horizon.Rounding.FLOOR, 0.0, null))
                        .syncLanding(Landing.arc(null))
                        .syncAdvanceAirborne(false)
                        .build())
                .mutate(MechanicsKeys.PLAYER, p -> PlayerConfig.builder(p)
                        .tickPing(true)
                        .relayWear(false)
                        .inputOrder(InputOrder.VANILLA.onArrival(ClientAttackPacket.class)) // knockback one round trip after the click; experimental
                        .build())
                .mutate(MechanicsKeys.BLOCKING, Mmc::shieldStun)
                .mutate(MechanicsKeys.PROJECTILES, Mmc::projectiles)
                .mutate(MechanicsKeys.ATTACK, a -> AttackConfig.builder(a)
                        .swingStrikes(SwingStrikeConfig.crystals())
                        // ghostcritfix: 10/10 crits fell, rose off a wind charge, and hit still rising
                        .criticalRule(AttackEvent.CriticalRule.modern(FallCheck.SINCE_GROUND))
                        .build())
                .build();
    }

    // pearl corpus 2026-12-30: floor hits land at the contact, body hits 1.6 out at the pearl's height. A wall hit
    // stands 0.4 toward -x/-z and 0.4 to one random side, sliding up to ~0.3 to clear: in front of north/west faces,
    // behind east/south ones, where it is usually blocked and the flight walks back instead (10/51 went through)
    private static ProjectileConfig projectiles(ProjectileConfig base) {
        PearlLanding landing = new PearlLanding(PearlLanding.FloorSpot.CONTACT,
                List.of(WallSpot.FREE_AXIS, WallSpot.PRE_MOVE, WallSpot.HISTORY), 1.6, PearlLanding.BodyHeight.CONTACT,
                PearlLanding.Standoff.NEGATIVE_AXIS, PearlLanding.Sides.RANDOM_ONE, 0.3);
        return base.toBuilder()
                .typeConfigs(ProjectileTypeConfig.builder(base.typeConfig(Pearl.KEY)).behavior(landing).build(),
                        // no random burn: 25/35/45 ticks for flight 1/2/3, every crossbow rocket and elytra boost
                        ProjectileTypeConfig.builder(base.typeConfig(FireworkRocket.KEY))
                                .rocket(Projectiles.rocket(r -> 10 * Projectiles.rocketFlight(r) + 5)).build())
                .build();
    }

    // a block pulls 0.5 even when whole, a tick late, into motion that later hits fold: 92/92 stuns fit
    private static BlockingConfig shieldStun(BlockingConfig base) {
        BlockingTypeConfig defaults = base.defaults();
        return base.toBuilder()
                .defaults(BlockingTypeConfig.builder(defaults != null ? defaults : BlockingTypeConfig.builder().build())
                        .blockPush(0.5)
                        .wholeBlockPushes(true)
                        .blockPushCarry(BlockPush.motion(1, 5))
                        .build())
                .build();
    }
}
