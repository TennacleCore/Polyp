package io.github.term4.polyp.mechanics.attack;

import io.github.term4.polyp.MechanicsProfile;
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

import static org.junit.jupiter.api.Assertions.assertEquals;

/** Hypixel walk-off crits, captured 2026-12-14: the last two falling moves before the hit, ground at y 64. */
class CritStepGateTest extends HeadlessServerTest {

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
        }
    }

    @Test
    void groundInsideLastStep() {
        // 1-block walk-off, last tick: 0.232 up, fell 0.304
        assertEquals(false, crit(Hypixel.profile(), 64.536, 64.232, "h"));
        assertEquals(true, crit(Vanilla18.profile(), 64.536, 64.232, "v"));
    }

    @Test
    void groundPastLastStep() {
        // one tick earlier: 0.536 up, fell 0.231
        assertEquals(true, crit(Hypixel.profile(), 64.767, 64.536, "e"));
    }
}
