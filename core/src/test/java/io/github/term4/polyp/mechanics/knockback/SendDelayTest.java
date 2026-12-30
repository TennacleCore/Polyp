package io.github.term4.polyp.mechanics.knockback;

import io.github.term4.polyp.api.event.knockback.KnockbackEvent;
import io.github.term4.polyp.presets.vanilla.Knockback;
import io.github.term4.polyp.presets.vanilla.Vanilla;
import io.github.term4.polyp.testsupport.FakePlayer;
import io.github.term4.polyp.testsupport.HeadlessServerTest;
import net.minestom.server.MinecraftServer;
import net.minestom.server.coordinate.Pos;
import net.minestom.server.coordinate.Vec;
import net.minestom.server.entity.Player;
import net.minestom.server.event.EventDispatcher;
import net.minestom.server.event.EventListener;
import net.minestom.server.event.player.PlayerMoveEvent;
import net.minestom.server.instance.Instance;
import net.minestom.server.network.packet.server.play.EntityVelocityPacket;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SendDelayTest extends HeadlessServerTest {

    private static final AtomicInteger IDS = new AtomicInteger();

    private record Pair(Instance inst, FakePlayer a, FakePlayer d) implements AutoCloseable {
        @Override public void close() {
            a.player.remove();
            d.player.remove();
        }
    }

    private static Pair pair() {
        Instance inst = flatInstance(Vanilla.profile());
        int id = IDS.incrementAndGet();
        FakePlayer a = FakePlayer.connect(inst, new Pos(8.5, 64, 8.5), "Sa" + id);
        FakePlayer d = FakePlayer.connect(inst, new Pos(8.5, 64, 10.5), "Sd" + id);
        Pos pos = d.player.getPosition();
        d.player.refreshOnGround(true);
        EventDispatcher.call(new PlayerMoveEvent(d.player, pos, true));
        d.sent.clear();
        return new Pair(inst, a, d);
    }

    private static List<Vec> velocities(FakePlayer p) {
        return p.sent(EntityVelocityPacket.class).stream()
                .filter(v -> v.entityId() == p.player.getEntityId()).map(EntityVelocityPacket::velocity).toList();
    }

    private static void ticked(Pair p) {
        services.knockback().apply(new KnockbackSnapshot(p.d().player, false, p.a().player, null, null, null));
    }

    @Test
    void tickedHitWaits() {
        try (Pair p = pair()) {
            ticked(p);
            assertTrue(velocities(p.d()).isEmpty());
            p.inst().tick(System.currentTimeMillis());
            List<Vec> sent = velocities(p.d());
            assertEquals(1, sent.size());
            // one ground step: 0.4 x 0.546, (0.3608 - 0.08) x 0.98
            assertEquals(0.2184, sent.getFirst().z(), 1e-3);
            assertEquals(0.2752, sent.getFirst().y(), 1e-3);
            p.inst().tick(System.currentTimeMillis());
            assertEquals(1, velocities(p.d()).size());
        }
    }

    // a resting victim, one ground step later; MineMen 1.21.11 captured the same three
    @Test
    void modernArrow() {
        double[][] want = {{0.2184, 0.2752}, {0.546, 0.3732}, {0.8736, 0.3732}};
        for (int punch = 0; punch < 3; punch++) {
            try (Pair p = pair()) {
                Player d = p.d().player;
                services.knockback().apply(new KnockbackSnapshot(d, false, null, d.getPosition().sub(1, 0, 1),
                        new Vec(0, 0, 1), Knockback.projectile(), punch));
                p.inst().tick(System.currentTimeMillis());
                Vec v = velocities(p.d()).getFirst();
                assertEquals(want[punch][0], v.z(), 1e-3, "punch " + punch);
                assertEquals(want[punch][1], v.y(), 1e-3, "punch " + punch);
                assertEquals(0, v.x(), 1e-6, "along the flight, not from the hit point");
            }
        }
    }

    private static void sendingNow(Runnable body) {
        EventListener<KnockbackEvent> now = EventListener.of(KnockbackEvent.class, e -> e.sendDelay(0));
        MinecraftServer.getGlobalEventHandler().addListener(now);
        try {
            body.run();
        } finally {
            MinecraftServer.getGlobalEventHandler().removeListener(now);
        }
    }

    @Test
    void eventOverride() {
        try (Pair p = pair()) {
            sendingNow(() -> ticked(p));
            assertEquals(0.3608, velocities(p.d()).getFirst().y(), 1e-3);
        }
    }

    @Test
    void sendNowDropsHeld() {
        try (Pair p = pair()) {
            ticked(p);
            sendingNow(() -> ticked(p));
            p.inst().tick(System.currentTimeMillis());
            assertEquals(1, velocities(p.d()).size());
        }
    }
}
