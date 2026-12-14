package io.github.term4.polyp.mechanics.attack;

import io.github.term4.polyp.MechanicsKeys;
import io.github.term4.polyp.MechanicsProfile;
import io.github.term4.polyp.config.FieldFns;
import io.github.term4.polyp.api.event.attack.AttackEvent;
import io.github.term4.polyp.presets.hypixel.Hypixel;
import io.github.term4.polyp.presets.vanilla18.Vanilla18;
import io.github.term4.polyp.testsupport.FakePlayer;
import io.github.term4.polyp.testsupport.HeadlessServerTest;
import net.minestom.server.MinecraftServer;
import net.minestom.server.coordinate.Pos;
import net.minestom.server.instance.Instance;
import net.minestom.server.network.packet.client.play.ClientPlayerPositionPacket;
import net.minestom.server.network.packet.client.play.ClientTeleportConfirmPacket;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Walk-off crits, Hypixel's captured 2026-12-14: the last two falling moves before the hit, ground at y 64. */
class CritGateTest extends HeadlessServerTest {

    private static final AtomicReference<Boolean> CRIT = new AtomicReference<>();

    @BeforeAll
    static void installAttack() {
        AttackSystem.install(polyp);
        MinecraftServer.getGlobalEventHandler().addListener(AttackEvent.class, e -> CRIT.set(e.critical()));
    }

    private static boolean crit(MechanicsProfile profile, double before, double at, String tag) {
        Instance inst = flatInstance(profile);
        FakePlayer attacker = FakePlayer.connect(inst, new Pos(8.5, 65, 8.5, 0f, 0f), "Ca" + tag);
        FakePlayer victim = FakePlayer.connect(inst, new Pos(8.5, 64, 10.5), "Cv" + tag);
        try {
            attacker.player.addPacketToQueue(new ClientTeleportConfirmPacket(attacker.player.getLastSentTeleportId()));
            for (double y : new double[]{before, at}) {
                attacker.player.addPacketToQueue(new ClientPlayerPositionPacket(new Pos(8.5, y, 8.5), (byte) 0));
            }
            attacker.player.interpretPacketQueue();
            CRIT.set(null);
            polyp.module(AttackSystem.class).apply(new AttackSnapshot(attacker.player, victim.player, null));
            return CRIT.get();
        } finally {
            attacker.player.remove();
            victim.player.remove();
            MinecraftServer.getInstanceManager().unregisterInstance(inst);
        }
    }

    private static MechanicsProfile gated(CritGate gate) {
        return Vanilla18.profile().toBuilder()
                .mutate(MechanicsKeys.ATTACK, a -> AttackConfig.builder(a).critGate(gate).build()).build();
    }

    @Test
    void groundInsideLastStep() {
        // 1-block walk-off, last tick: 0.232 up, fell 0.304
        assertFalse(crit(Hypixel.profile(), 64.536, 64.232, "h"));
        assertTrue(crit(Vanilla18.profile(), 64.536, 64.232, "v"));
    }

    @Test
    void groundPastLastStep() {
        // one tick earlier: 0.536 up, fell 0.231
        assertTrue(crit(Hypixel.profile(), 64.767, 64.536, "e"));
    }

    @Test
    void fixedHeightIgnoresStep() {
        assertFalse(crit(gated(CritGate.height(0.6)), 64.767, 64.536, "f"));
        assertTrue(crit(gated(CritGate.height(0.2)), 64.536, 64.232, "g"));
    }

    @Test
    void lambdaGateSeesTheFall() {
        assertFalse(crit(gated(fall -> fall.lastFall() > 0.3), 64.536, 64.232, "l"));
        assertTrue(crit(gated(fall -> fall.lastFall() > 0.3), 64.767, 64.536, "m"));
    }

    @Test
    void dataNamesParse() {
        CritGate gate = FieldFns.parse(CritGate.class, "any(height(0.1), step(1.0, 0.0))", "test");
        assertFalse(crit(gated(gate), 64.536, 64.232, "p"));
        assertTrue(crit(gated(FieldFns.parse(CritGate.class, "none", "test")), 64.536, 64.232, "n"));
    }
}
