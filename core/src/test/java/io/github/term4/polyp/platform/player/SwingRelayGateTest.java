package io.github.term4.polyp.platform.player;

import io.github.term4.polyp.testsupport.FakePlayer;
import io.github.term4.polyp.testsupport.HeadlessServerTest;
import net.minestom.server.coordinate.Pos;
import net.minestom.server.entity.PlayerHand;
import net.minestom.server.listener.AnimationListener;
import net.minestom.server.network.packet.client.play.ClientPunchPacket;
import net.minestom.server.network.packet.server.play.SwingAnimationPacket;
import net.minestom.server.potion.Potion;
import net.minestom.server.potion.PotionEffect;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Vanilla relays a swing only once the last is half done: one every four ticks, plus a second click in the same tick.
 *  26.4: the client relay is {@code AnimationListener.punchListener} (gated through PlayerHandAnimationEvent),
 *  and server-initiated swings funnel through {@code swingHand} - both share the one gate. */
class SwingRelayGateTest extends HeadlessServerTest {

    @Test
    void everyFourthTickRelays() {
        instance.loadChunk(0, 56).join();
        FakePlayer swinger = FakePlayer.connect(instance, new Pos(0.5, 64, 896.5), "SwingA");
        FakePlayer viewer = FakePlayer.connect(instance, new Pos(2.5, 64, 896.5), "SwingV");
        try {
            PolypPlayer op = (PolypPlayer) swinger.player;
            long deadline = System.currentTimeMillis() + 2000;
            while (!op.getViewers().contains(viewer.player) && System.currentTimeMillis() < deadline) Thread.onSpinWait();
            assertTrue(op.getViewers().contains(viewer.player), "viewed");

            viewer.sent.clear();
            punch(op);
            punch(op);
            assertEquals(2, swings(viewer, op), "a second click inside the same tick restarts the arm");
            for (int tick = 1; tick <= 3; tick++) {
                op.tick(System.nanoTime());
                punch(op);
            }
            assertEquals(2, swings(viewer, op), "not half done before tick 4");
            op.tick(System.nanoTime());
            punch(op);
            assertEquals(3, swings(viewer, op));

            // haste I shortens the swing to 5 ticks: half done at 2, so the third tick relays
            for (int tick = 1; tick <= 6; tick++) op.tick(System.nanoTime());
            op.addEffect(new Potion(PotionEffect.HASTE, 0, 200));
            viewer.sent.clear();
            punch(op);
            for (int tick = 1; tick <= 2; tick++) {
                op.tick(System.nanoTime());
                punch(op);
            }
            assertEquals(1, swings(viewer, op));
            op.tick(System.nanoTime());
            punch(op);
            assertEquals(2, swings(viewer, op), "haste: the third tick");

            // server-initiated swings share the gate (the swingHand funnel)
            viewer.sent.clear();
            op.swingMainHand(); // second click in the relay's tick: the same-tick exception relays it
            op.tick(System.nanoTime());
            op.swingMainHand();
            assertEquals(1, swings(viewer, op), "server swing gated until half done");
            op.tick(System.nanoTime());
            op.tick(System.nanoTime());
            op.swingMainHand();
            assertEquals(2, swings(viewer, op), "server swing relays at half done");
        } finally {
            swinger.player.remove();
            viewer.player.remove();
        }
    }

    /** One client punch through Minestom's own relay (PlayerHandAnimationEvent, then SwingAnimationPacket to viewers). */
    private static void punch(PolypPlayer op) {
        AnimationListener.punchListener(new ClientPunchPacket(), op);
    }

    private static long swings(FakePlayer viewer, PolypPlayer of) {
        return viewer.sent(SwingAnimationPacket.class).stream()
                .filter(p -> p.entityId() == of.getEntityId() && p.hand() == PlayerHand.MAIN)
                .count();
    }
}
