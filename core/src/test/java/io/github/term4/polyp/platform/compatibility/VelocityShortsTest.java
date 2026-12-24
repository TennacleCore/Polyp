package io.github.term4.polyp.platform.compatibility;

import io.github.term4.polyp.config.KeySet;
import io.github.term4.polyp.platform.clientmods.Capability;
import io.github.term4.polyp.platform.player.PacketDelay;
import io.github.term4.polyp.platform.player.PolypPlayer;
import io.github.term4.polyp.testsupport.CapturingConnection;
import io.github.term4.polyp.testsupport.HeadlessServerTest;
import io.github.term4.polyp.testsupport.TestMods;
import io.github.term4.polyp.tracking.motion.LegacyVelocity;
import net.minestom.server.property.ServerProperties;
import net.minestom.server.coordinate.Pos;
import net.minestom.server.coordinate.Vec;
import net.minestom.server.entity.EntityType;
import net.minestom.server.network.ConnectionState;
import net.minestom.server.network.NetworkBuffer;
import net.minestom.server.network.packet.server.CachedPacket;
import net.minestom.server.network.packet.server.common.PluginMessagePacket;
import net.minestom.server.network.packet.server.play.EntityHeadLookPacket;
import net.minestom.server.network.packet.server.play.EntityImpulsePacket;
import net.minestom.server.network.packet.server.play.EntityVelocityPacket;
import net.minestom.server.network.packet.server.play.SpawnEntityPacket;
import net.minestom.server.network.player.GameProfile;
import org.junit.jupiter.api.Test;

import java.util.HexFormat;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The velocity_shorts chain, arbitration to the swap on the send path. */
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

    private static PluginMessagePacket onlyShorts(CapturingConnection conn) {
        assertTrue(conn.sent.stream().noneMatch(EntityVelocityPacket.class::isInstance), "vanilla velocity leaked");
        return (PluginMessagePacket) conn.sent.stream().filter(PluginMessagePacket.class::isInstance).findFirst().orElseThrow();
    }

    private static void assertShorts(PluginMessagePacket shorts, int entityId) {
        assertEquals("shorts:velocity_shorts", shorts.channel());
        NetworkBuffer buf = NetworkBuffer.wrap(shorts.data(), 0, shorts.data().length);
        assertEquals(entityId, buf.read(NetworkBuffer.VAR_INT));
        short[] sent = { buf.read(NetworkBuffer.SHORT), buf.read(NetworkBuffer.SHORT), buf.read(NetworkBuffer.SHORT) };
        assertArrayEquals(LegacyVelocity.wireShorts(VELOCITY_BT.mul(ServerProperties.SERVER_TICKS_PER_SECOND.get())), sent);
        assertEquals(0, buf.readableBytes());
    }

    @Test
    void ownVelocitySwapped() {
        var conn = new CapturingConnection();
        var session = new TestMods.Session[1];
        PolypPlayer p = modPlayer(conn, true, true, session);
        assertTrue(p.compat().mods().defers(Capability.VELOCITY_SHORTS));
        assertEquals(Set.of(Capability.VELOCITY_SHORTS), session[0].sent.getLast());

        conn.sent.clear();
        p.sendPacket(new EntityVelocityPacket(p.getEntityId(), VELOCITY_BT));
        assertShorts(onlyShorts(conn), p.getEntityId());
    }

    @Test
    void groupedVelocitySwapped() {
        var conn = new CapturingConnection();
        PolypPlayer p = modPlayer(conn, true, true, new TestMods.Session[1]);
        conn.sent.clear();
        p.sendPacket(new CachedPacket(new EntityVelocityPacket(4242, VELOCITY_BT)));
        assertShorts(onlyShorts(conn), 4242);
    }

    @Test
    void heldVelocitySwappedOnRelease() {
        var conn = new CapturingConnection();
        PolypPlayer p = modPlayer(conn, true, true, new TestMods.Session[1]);
        conn.setServerState(ConnectionState.PLAY); // the outbox holds nothing outside play
        // held as the velocity it is: the delay's packet list names entity_velocity
        p.packetDelay(new PacketDelay(PacketDelay.Rule.UNACKNOWLEDGED,
                KeySet.only(PacketDelay.key(EntityVelocityPacket.class)), 10_000));
        p.sendPacket(new EntityHeadLookPacket(1, 0f)); // in flight, unacknowledged
        conn.sent.clear();
        p.sendPacket(new EntityVelocityPacket(p.getEntityId(), VELOCITY_BT));
        assertTrue(conn.sent.isEmpty(), "held");
        p.packetDelay(null);
        assertShorts(onlyShorts(conn), p.getEntityId());
    }

    @Test
    void spawnFollowedByShorts() {
        var conn = new CapturingConnection();
        PolypPlayer p = modPlayer(conn, true, true, new TestMods.Session[1]);
        conn.sent.clear();
        p.sendPacket(new SpawnEntityPacket(4242, UUID.randomUUID(), EntityType.SNOWBALL, Pos.ZERO, 0f, 0, VELOCITY_BT));
        p.sendPacket(new SpawnEntityPacket(4343, UUID.randomUUID(), EntityType.ARMOR_STAND, Pos.ZERO, 0f, 0, Vec.ZERO));
        assertEquals(3, conn.sent.size());
        assertTrue(conn.sent.getFirst() instanceof SpawnEntityPacket, "the spawn stays vanilla");
        assertShorts((PluginMessagePacket) conn.sent.get(1), 4242);
        assertTrue(conn.sent.getLast() instanceof SpawnEntityPacket, "a still spawn needs nothing after it");
    }

    @Test
    void unadvertisedGetsNoShorts() {
        var conn = new CapturingConnection();
        PolypPlayer p = modPlayer(conn, true, false, new TestMods.Session[1]);
        assertFalse(p.compat().mods().defers(Capability.VELOCITY_SHORTS));
        assertVanilla(conn, p);
    }

    @Test
    void shortsNeedTheKnob() {
        var conn = new CapturingConnection();
        PolypPlayer p = modPlayer(conn, false, true, new TestMods.Session[1]);
        assertFalse(p.compat().mods().defers(Capability.VELOCITY_SHORTS));
        assertVanilla(conn, p);
    }

    @Test
    void explosionPushSwapped() {
        var conn = new CapturingConnection();
        PolypPlayer p = new PolypPlayer(conn, new GameProfile(UUID.randomUUID(), "PushTest"));
        p.compat().apply(Compat18.config(), p);
        p.compat().mods().attach(TestMods.session("push", 0, true, Capability.EXPLOSION_PUSH));
        polyp.clientMods().apply(p);
        conn.sent.clear();
        p.sendPacket(new EntityImpulsePacket(p.getEntityId(), new Vec(1, -0.5, 0.1)));
        p.sendPacket(new EntityImpulsePacket(4242, Vec.ONE));
        var push = (PluginMessagePacket) conn.sent.getFirst();
        assertEquals("push:explosion_push", push.channel());
        assertArrayEquals(HexFormat.of().parseHex("3f800000bf0000003dcccccd"), push.data());
        assertTrue(conn.sent.getLast() instanceof EntityImpulsePacket, "another body's push is not ours to add");
    }

    private static void assertVanilla(CapturingConnection conn, PolypPlayer p) {
        conn.sent.clear();
        p.sendPacket(new EntityVelocityPacket(p.getEntityId(), VELOCITY_BT));
        assertTrue(conn.sent.stream().anyMatch(EntityVelocityPacket.class::isInstance));
        assertTrue(conn.sent.stream().noneMatch(PluginMessagePacket.class::isInstance));
    }
}
