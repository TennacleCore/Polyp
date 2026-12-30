package io.github.term4.polyp.mechanics.attack;

import io.github.term4.polyp.MechanicsKeys;
import io.github.term4.polyp.MechanicsProfile;
import io.github.term4.polyp.config.FieldFns;
import io.github.term4.polyp.api.event.attack.AttackEvent;
import io.github.term4.polyp.presets.hypixel.Hypixel;
import io.github.term4.polyp.presets.vanilla18.Vanilla18;
import io.github.term4.polyp.tracking.motion.FallCheck;
import io.github.term4.polyp.tracking.motion.GroundCheck;
import io.github.term4.polyp.testsupport.FakePlayer;
import io.github.term4.polyp.testsupport.HeadlessServerTest;
import net.minestom.server.MinecraftServer;
import net.minestom.server.coordinate.Pos;
import net.minestom.server.instance.Instance;
import net.minestom.server.network.packet.client.play.ClientPlayerPositionPacket;
import net.minestom.server.network.packet.client.play.ClientTeleportConfirmPacket;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Moves before the hit over ground at y 64; Hypixel's walk-offs captured 2026-12-14. */
class CriticalRuleTest extends HeadlessServerTest {

    private static final AtomicReference<Boolean> CRIT = new AtomicReference<>();
    private static final AtomicInteger CRIT_IDS = new AtomicInteger();

    @BeforeAll
    static void installAttack() {
        AttackSystem.install(polyp);
        MinecraftServer.getGlobalEventHandler().addListener(AttackEvent.class, e -> CRIT.set(e.critical()));
    }

    private static boolean crit(MechanicsProfile profile, String tag, double... moves) {
        Instance inst = flatInstance(profile);
        FakePlayer attacker = FakePlayer.connect(inst, new Pos(8.5, 65, 8.5, 0f, 0f), "Ca" + tag);
        FakePlayer victim = FakePlayer.connect(inst, new Pos(8.5, 64, 10.5), "Cv" + tag);
        try {
            attacker.player.addPacketToQueue(new ClientTeleportConfirmPacket(attacker.player.getLastSentTeleportId(), attacker.player.getPosition()));
            for (double y : moves) {
                attacker.player.addPacketToQueue(new ClientPlayerPositionPacket(new Pos(8.5, y, 8.5), (byte) 0));
            }
            attacker.player.interpretPacketQueue();
            CRIT.set(null);
            polyp.module(AttackSystem.class).apply(new AttackSnapshot(attacker.player, victim.player, null));
            return CRIT.get();
        } finally {
            attacker.player.remove();
            victim.player.remove();
        }
    }

    private static boolean crit(MechanicsProfile profile, double... moves) {
        return crit(profile, "r" + CRIT_IDS.incrementAndGet(), moves);
    }

    private static MechanicsProfile ruled(AttackEvent.CriticalRule rule) {
        return Vanilla18.profile().toBuilder()
                .mutate(MechanicsKeys.ATTACK, a -> AttackConfig.builder(a).criticalRule(rule).build()).build();
    }

    @Test
    void groundInsideLastStep() {
        // 1-block walk-off, last tick: 0.232 up, fell 0.304
        assertFalse(crit(Hypixel.profile(), 64.536, 64.232));
        assertTrue(crit(Vanilla18.profile(), 64.536, 64.232));
    }

    @Test
    void groundPastLastStep() {
        // one tick earlier: 0.536 up, fell 0.231
        assertTrue(crit(Hypixel.profile(), 64.767, 64.536));
    }

    @Test
    void fallOutlivesTheRise() {
        // fallDistance stays above 0 until the ground
        assertTrue(crit(Vanilla18.profile(), 66, 65.8, 65.9));
    }

    @Test
    void fallingIsThisMove() {
        AttackEvent.CriticalRule falling = AttackEvent::attackerFalling;
        assertTrue(crit(ruled(falling), 66, 65.8));
        assertFalse(crit(ruled(falling), 66, 65.8, 65.9));
    }

    @Test
    void riseEndsServerFall() {
        AttackEvent.CriticalRule rule = AttackEvent.CriticalRule.airborne(GroundCheck.CLIENT, FallCheck.SINCE_RISE);
        assertFalse(crit(ruled(rule), 66, 65.8, 65.9));
        assertFalse(crit(ruled(rule), 66, 65.8, 65.9, 65.9));
        assertTrue(crit(ruled(rule), 66, 65.8, 65.9, 65.7));
    }

    @Test
    void fallCheckNamesParse() {
        assertFalse(crit(ruled(FieldFns.parse(AttackEvent.CriticalRule.class, "airborne(client, since-rise)", "test")), 66, 65.8, 65.9));
        assertTrue(crit(ruled(FieldFns.parse(AttackEvent.CriticalRule.class, "airborne(client, since-ground)", "test")), 66, 65.8, 65.9));
    }

    @Test
    void risingNeverFell() {
        assertFalse(crit(Vanilla18.profile(), 65.2, 65.4, 65.5));
    }

    @Test
    void fixedHeightStep() {
        assertFalse(crit(ruled(AttackEvent.CriticalRule.airborne(GroundCheck.step(0, 0.6))), 64.767, 64.536));
        assertTrue(crit(ruled(AttackEvent.CriticalRule.airborne(GroundCheck.step(0, 0.2))), 64.536, 64.232));
    }

    @Test
    void dataNamesParse() {
        assertFalse(crit(ruled(FieldFns.parse(AttackEvent.CriticalRule.class, "airborne(step(1.0, 0.0))", "test")), 64.536, 64.232));
        assertTrue(crit(ruled(FieldFns.parse(AttackEvent.CriticalRule.class, "vanilla", "test")), 64.536, 64.232));
    }
}
