package io.github.term4.polyp.presets.mmc;

import io.github.term4.polyp.MechanicsKeys;
import io.github.term4.polyp.MechanicsProfile;
import io.github.term4.polyp.mechanics.attack.AttackConfig;
import io.github.term4.polyp.mechanics.attack.SwingStrikeConfig;
import io.github.term4.polyp.mechanics.blocking.BlockPush;
import io.github.term4.polyp.mechanics.blocking.BlockingConfig;
import io.github.term4.polyp.mechanics.blocking.BlockingTypeConfig;
import io.github.term4.polyp.mechanics.knockback.KnockbackConfig;
import io.github.term4.polyp.mechanics.knockback.sync.Horizon;
import io.github.term4.polyp.mechanics.knockback.sync.Landing;
import io.github.term4.polyp.mechanics.knockback.sync.Latency;
import io.github.term4.polyp.platform.player.InputOrder;
import io.github.term4.polyp.platform.player.PlayerConfig;
import io.github.term4.polyp.presets.vanilla.Vanilla;
import net.minestom.server.network.packet.client.play.ClientAttackPacket;
import net.minestom.server.world.Difficulty;

/**
 * <b>MineMen modern</b> preset: its 1.21.11 servers as captured 2026-12-29/30, the {@link Vanilla} baseline with
 * MineMen's knockback sync, attacks handled on arrival, shield stun and fast crystals. Ground hits, the airborne arc, crits and totems matched
 * vanilla in the captures.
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
                        .inputOrder(InputOrder.VANILLA.onArrival(ClientAttackPacket.class)) // knockback one round trip after the click; experimental
                        .build())
                .mutate(MechanicsKeys.BLOCKING, Mmc::shieldStun)
                .mutate(MechanicsKeys.ATTACK, a -> AttackConfig.builder(a).swingStrikes(SwingStrikeConfig.crystals()).build())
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
