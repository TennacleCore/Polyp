package io.github.term4.polyp.platform.clientmods.mods;

import io.github.term4.polyp.platform.clientmods.Capability;
import io.github.term4.polyp.platform.player.PolypPlayer;
import io.github.term4.polyp.testsupport.CapturingConnection;
import io.github.term4.polyp.testsupport.HeadlessServerTest;
import net.minestom.server.network.packet.server.common.PluginMessagePacket;
import net.minestom.server.network.player.GameProfile;
import org.junit.jupiter.api.Test;

import java.util.HexFormat;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The same bytes as Cuttlefish's ProtocolTest. */
class CuttlefishBytesTest extends HeadlessServerTest {

    private static byte[] hex(String s) { return HexFormat.of().parseHex(s.replace(" ", "")); }

    @Test
    void helloWantAck() {
        ProtocolMod mod = ProtocolMod.cuttlefish();
        var conn = new CapturingConnection();
        PolypPlayer p = new PolypPlayer(conn, new GameProfile(UUID.randomUUID(), "BytesTest"));

        var session = (ProtocolMod.Session) mod.handshake(p, mod.hello(),
                hex("05 302e312e30 01 01 0a 737072696e745f6f6666 01 09 616e696d617469756d 03 342e35"));
        assertEquals("0.1.0", session.version());
        assertEquals(Set.of(Capability.SPRINT_OFF), session.offers());
        assertEquals(Map.of("animatium", "4.5"), session.beside());

        session.send(p, Map.of(Capability.SPRINT_OFF, Map.of()), Set.of(Capability.SPRINT_OFF));
        PluginMessagePacket want = conn.sent.stream().filter(PluginMessagePacket.class::isInstance)
                .map(PluginMessagePacket.class::cast).reduce((a, b) -> b).orElseThrow();
        assertEquals(mod.want(), want.channel());
        assertArrayEquals(hex("01 01 0a 737072696e745f6f6666 00 01 0a 737072696e745f6f6666 00"), want.data());

        session.send(p, Map.of(Capability.SNEAK_EDGE, Map.of("drop", 0.5)), Set.of());
        want = conn.sent.stream().filter(PluginMessagePacket.class::isInstance).map(PluginMessagePacket.class::cast).reduce((a, b) -> b).orElseThrow();
        assertArrayEquals(hex("02 01 0a 736e65616b5f65646765 01 04 64726f70 3fe0000000000000 00 00"), want.data());
        session.send(p, Map.of(Capability.SPRINT_OFF, Map.of()), Set.of());

        assertTrue(session.receive(mod.ack(), hex("03 01 0a 737072696e745f6f6666")));
        assertTrue(session.applied(Capability.SPRINT_OFF));
        assertFalse(session.refuses(), "a mod that says nothing of it");
        assertTrue(session.receive(mod.ack(), hex("03 00 01")));
        assertTrue(session.refuses());
        assertTrue(session.receive(mod.ack(), hex("03 01 0a 737072696e745f6f6666 00 01 0a 737072696e745f6f6666 01 01 61 3ff0000000000000")));
        assertEquals(Map.of("a", 1.0), session.running(Capability.SPRINT_OFF));
        assertTrue(mod.handshake(p, mod.hello(), hex("05 302e312e30 01 00 00 01")).refuses());
        assertFalse(session.testing(), "a mod that says nothing of it");
        assertTrue(mod.handshake(p, mod.hello(), hex("05 302e312e30 01 00 00 00 01")).testing());
        assertTrue(session.receive(mod.ack(), hex("03 00 00 00 01")));
        assertTrue(session.testing());
    }
}
