package io.github.term4.polyp.platform.compatibility;

import io.github.term4.polyp.platform.clientmods.Capability;
import io.github.term4.polyp.platform.player.PolypPlayer;
import io.github.term4.polyp.testsupport.CapturingConnection;
import io.github.term4.polyp.testsupport.HeadlessServerTest;
import io.github.term4.polyp.testsupport.TestMods;
import io.github.term4.polyp.tracking.motion.LegacyVelocity;
import net.minestom.server.MinecraftServer;
import net.minestom.server.ServerFlag;
import net.minestom.server.coordinate.Vec;
import net.minestom.server.event.EventDispatcher;
import net.minestom.server.event.player.PlayerPacketOutEvent;
import net.minestom.server.network.NetworkBuffer;
import net.minestom.server.network.packet.server.BufferedPacket;
import net.minestom.server.network.packet.server.play.EntityVelocityPacket;
import net.minestom.server.network.player.GameProfile;
import org.junit.jupiter.api.Test;

import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The velocity_shorts chain, arbitration to velocity rewrite. {@code PlayerPacketOutEvent} is dispatched directly:
 * it only fires on the socket write path, which a headless connection doesn't have.
 */
class VelocityShortsTest extends HeadlessServerTest {

    private static final Vec VELOCITY_BT = new Vec(0.55, 0.4, -0.1);

    private static PolypPlayer modPlayer(CapturingConnection conn, boolean shortsKnob, boolean advertised,
                                         TestMods.Session[] session) {
        PolypPlayer p = new PolypPlayer(conn, new GameProfile(UUID.randomUUID(), "ShortsTest"));
        p.compat().apply(Compat18.config().toBuilder().nativeShortVelocity(shortsKnob).build(), p);
        session[0] = TestMods.session("shorts", 0, advertised, Capability.VELOCITY_SHORTS);
        p.compat().mods().attach(session[0]);
        polyp.clientMods().apply(p);
        return p;
    }

    private static PlayerPacketOutEvent dispatchVelocity(PolypPlayer p) {
        var event = new PlayerPacketOutEvent(p, new EntityVelocityPacket(p.getEntityId(), VELOCITY_BT));
        EventDispatcher.call(event);
        return event;
    }

    @Test
    void rewritesVelocityToShorts() {
        var conn = new CapturingConnection();
        var session = new TestMods.Session[1];
        PolypPlayer p = modPlayer(conn, true, true, session);
        try {
            assertTrue(p.compat().mods().defers(Capability.VELOCITY_SHORTS));
            assertEquals(Set.of(Capability.VELOCITY_SHORTS), session[0].sent.getLast());

            conn.sent.clear();
            assertTrue(dispatchVelocity(p).isCancelled(), () -> "LpVec3 velocity must be cancelled (mods=" + p.compat().mods() + ")");
            BufferedPacket shorts = (BufferedPacket) conn.sent.stream()
                    .filter(BufferedPacket.class::isInstance).findFirst().orElseThrow();
            NetworkBuffer buf = shorts.buffer();
            buf.readIndex(3); // 3-byte length, then with compression a data length (0 = uncompressed, always at 14 bytes)
            if (MinecraftServer.getCompressionThreshold() > 0) assertEquals(0, buf.read(NetworkBuffer.VAR_INT));
            buf.read(NetworkBuffer.VAR_INT); // packet id
            assertEquals(p.getEntityId(), buf.read(NetworkBuffer.VAR_INT));
            short[] sent = { buf.read(NetworkBuffer.SHORT), buf.read(NetworkBuffer.SHORT), buf.read(NetworkBuffer.SHORT) };
            assertArrayEquals(LegacyVelocity.wireShorts(VELOCITY_BT.mul(ServerFlag.SERVER_TICKS_PER_SECOND)), sent);
        } finally {
            p.compat().releaseArmed();
        }
    }

    @Test
    void unadvertisedGetsNoShorts() {
        var conn = new CapturingConnection();
        PolypPlayer p = modPlayer(conn, true, false, new TestMods.Session[1]);
        assertFalse(p.compat().mods().defers(Capability.VELOCITY_SHORTS));
        conn.sent.clear();
        assertFalse(dispatchVelocity(p).isCancelled());
        assertTrue(conn.sent.isEmpty());
    }

    @Test
    void shortsNeedTheKnob() {
        var conn = new CapturingConnection();
        PolypPlayer p = modPlayer(conn, false, true, new TestMods.Session[1]);
        assertFalse(p.compat().mods().defers(Capability.VELOCITY_SHORTS));
        conn.sent.clear();
        assertFalse(dispatchVelocity(p).isCancelled());
        assertTrue(conn.sent.isEmpty());
    }
}
