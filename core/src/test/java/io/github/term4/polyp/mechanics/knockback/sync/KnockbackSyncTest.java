package io.github.term4.polyp.mechanics.knockback.sync;

import io.github.term4.polyp.MechanicsKeys;
import io.github.term4.polyp.config.FieldFns;
import io.github.term4.polyp.mechanics.attack.AttackSnapshot;
import io.github.term4.polyp.mechanics.attack.AttackSystem;
import io.github.term4.polyp.mechanics.blocking.BlockPush;
import io.github.term4.polyp.mechanics.knockback.KnockbackConfig;
import io.github.term4.polyp.presets.vanilla.Vanilla;
import io.github.term4.polyp.testsupport.FakePlayer;
import io.github.term4.polyp.testsupport.HeadlessServerTest;
import net.minestom.server.coordinate.Pos;
import net.minestom.server.event.EventDispatcher;
import net.minestom.server.event.player.PlayerMoveEvent;
import net.minestom.server.entity.Player;
import net.minestom.server.instance.Instance;
import net.minestom.server.network.packet.server.play.EntityVelocityPacket;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

class KnockbackSyncTest extends HeadlessServerTest {

    private static final AtomicInteger IDS = new AtomicInteger();

    @BeforeAll
    static void install() {
        AttackSystem.install(polyp);
    }

    private static void move(Player p, double y, boolean onGround) {
        Pos pos = new Pos(8.5, y, 10.5);
        p.refreshPosition(pos, true, false);
        p.refreshOnGround(onGround);
        EventDispatcher.call(new PlayerMoveEvent(p, pos, onGround));
    }

    /** Vertical velocity sent to an airborne victim when the sync's landing answers {@code lands}. */
    private static double airHitY(boolean lands) {
        Instance inst = flatInstance(Vanilla.profile().toBuilder()
                .mutate(MechanicsKeys.KNOCKBACK, kb -> KnockbackConfig.builder(kb)
                        .syncLatency(Latency.fixed(200))
                        .syncLanding((v, t) -> lands)
                        .build())
                .build());
        int id = IDS.incrementAndGet();
        FakePlayer a = FakePlayer.connect(inst, new Pos(8.5, 64, 8.5), "Ka" + id);
        FakePlayer d = FakePlayer.connect(inst, new Pos(8.5, 64, 10.5), "Kd" + id);
        try {
            move(d.player, 64, true);
            move(d.player, 64.42, false);
            move(d.player, 64.75, false);
            d.sent.clear();
            polyp.module(AttackSystem.class).apply(new AttackSnapshot(a.player, d.player, null));
            return d.sent(EntityVelocityPacket.class).stream().filter(v -> v.entityId() == d.player.getEntityId())
                    .findFirst().orElseThrow().velocity().y();
        } finally {
            a.player.remove();
            d.player.remove();
        }
    }

    @Test
    void landingHitsGrounded() {
        assertEquals(0.3608, airHitY(true), 1e-3);
        assertNotEquals(0.3608, airHitY(false), 1e-2);
    }

    @Test
    void horizonTicks() {
        FakePlayer p = FakePlayer.connect(flatInstance(Vanilla.profile()), new Pos(0.5, 64, 0.5), "Kh" + IDS.incrementAndGet());
        try {
            Horizon guarded = new Horizon(1, 0, Horizon.Rounding.FLOOR, 0, 20.0);
            assertEquals(2, guarded.ticks(p.player, 100));
            assertEquals(2, guarded.ticks(p.player, 400));
            assertEquals(4, new Horizon(1, 0, Horizon.Rounding.FLOOR, 0, null).ticks(p.player, 228));
            assertEquals(5, new Horizon(1, -25, Horizon.Rounding.CEIL, 25, null).ticks(p.player, 228));
            assertNull(new Horizon(1, -25, Horizon.Rounding.CEIL, 25, null).ticks(p.player, 20));
        } finally {
            p.player.remove();
        }
    }

    @Test
    void parses() {
        assertNotNull(FieldFns.parse(Latency.class, "tick-ping(mean, 20)", "test"));
        assertEquals(new Horizon(1, -25, Horizon.Rounding.CEIL, 25, 20.0),
                FieldFns.parse(Horizon.class, "horizon(1, -25, ceil, 25, 20)", "test"));
        assertNotNull(FieldFns.parse(Landing.class, "arc(1.3)", "test"));
        assertNotNull(FieldFns.parse(BlockPush.class, "motion(1, 5)", "test"));
    }
}
