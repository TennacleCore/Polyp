package io.github.term4.polyp.platform.player;

import io.github.term4.polyp.util.HeldItems;
import io.github.term4.polyp.platform.compatibility.CompatConfig;
import io.github.term4.polyp.testsupport.FakePlayer;
import io.github.term4.polyp.tracking.ClientVersion;
import io.github.term4.polyp.testsupport.HeadlessServerTest;
import net.minestom.server.coordinate.Pos;
import net.minestom.server.entity.PlayerHand;
import net.minestom.server.event.EventDispatcher;
import net.minestom.server.event.player.PlayerHandAnimationEvent;
import net.minestom.server.item.component.SwingAnimation;
import net.minestom.server.listener.AnimationListener;
import net.minestom.server.network.packet.client.play.ClientPunchPacket;
import net.minestom.server.network.packet.server.play.SwingAnimationPacket;
import net.minestom.server.potion.Potion;
import net.minestom.server.potion.PotionEffect;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Vanilla relays a swing only once the last is half done: one every four ticks, plus a second click in the same tick. */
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

            // server swings share the gate
            viewer.sent.clear();
            op.swingMainHand(); // same tick as the last punch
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

    @Test
    void useSwingIsTheClients() {
        assertEquals(1, useSwings(47, "SwingL"), "a 1.8 placement: its own swing, not the server's too");
        assertEquals(1, useSwings(ClientVersion.OWN_USE_SWING_PROTOCOL_MAX + 1, "SwingM"), "26.3 sends none: the server's");
    }

    // the server's block-use swing, then the punch a pre-26.3 client sends for the same click
    private static long useSwings(int protocol, String name) {
        instance.loadChunk(0, 57).join();
        FakePlayer swinger = FakePlayer.connect(instance, new Pos(0.5, 64, 912.5), name);
        FakePlayer viewer = FakePlayer.connect(instance, new Pos(2.5, 64, 912.5), name + "V");
        try {
            PolypPlayer op = (PolypPlayer) swinger.player;
            long deadline = System.currentTimeMillis() + 2000;
            while (!op.getViewers().contains(viewer.player) && System.currentTimeMillis() < deadline) Thread.onSpinWait();
            polyp.clientInfo().setProtocol(op, protocol);
            viewer.sent.clear();
            EventDispatcher.callCancellable(new PlayerHandAnimationEvent(op, PlayerHand.MAIN), () -> op.sendPacketToViewers(
                    new SwingAnimationPacket(op.getEntityId(), PlayerHand.MAIN, SwingAnimation.DEFAULT)));
            if (protocol <= ClientVersion.OWN_USE_SWING_PROTOCOL_MAX) {
                op.addPacketToQueue(new ClientPunchPacket());
                op.interpretPacketQueue();
            }
            return swings(viewer, op);
        } finally {
            swinger.player.remove();
            viewer.player.remove();
        }
    }

    private static void punch(PolypPlayer op) {
        AnimationListener.punchListener(new ClientPunchPacket(), op);
    }

    private static long swings(FakePlayer viewer, PolypPlayer of) {
        return viewer.sent(SwingAnimationPacket.class).stream()
                .filter(p -> p.entityId() == of.getEntityId() && p.hand() == PlayerHand.MAIN)
                .count();
    }

    @Test
    void useSwingsCanBeOff() {
        instance.loadChunk(0, 58).join();
        FakePlayer swinger = FakePlayer.connect(instance, new Pos(0.5, 64, 928.5), "SwingOff");
        FakePlayer viewer = FakePlayer.connect(instance, new Pos(2.5, 64, 928.5), "SwingOffV");
        try {
            PolypPlayer op = (PolypPlayer) swinger.player;
            long deadline = System.currentTimeMillis() + 2000;
            while (!op.getViewers().contains(viewer.player) && System.currentTimeMillis() < deadline) Thread.onSpinWait();
            polyp.clientInfo().setProtocol(op, ClientVersion.OWN_USE_SWING_PROTOCOL_MAX + 1);
            op.compat().apply(CompatConfig.builder().suppressUseSwing(true).build(), op);
            viewer.sent.clear();
            HeldItems.useSwing(op, PlayerHand.MAIN);
            HeldItems.useSwing(op, PlayerHand.OFF);
            assertEquals(0, viewer.sent(SwingAnimationPacket.class).size(), "no use swing, either hand");
            op.addPacketToQueue(new ClientPunchPacket());
            op.interpretPacketQueue();
            assertEquals(1, swings(viewer, op), "a punch still swings");
        } finally {
            swinger.player.remove();
            viewer.player.remove();
        }
    }
}
