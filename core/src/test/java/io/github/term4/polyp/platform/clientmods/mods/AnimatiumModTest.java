package io.github.term4.polyp.platform.clientmods.mods;

import io.github.term4.polyp.platform.clientmods.Capability;
import io.github.term4.polyp.platform.compatibility.Compat18;
import io.github.term4.polyp.platform.player.PolypPlayer;
import io.github.term4.polyp.testsupport.CapturingConnection;
import io.github.term4.polyp.testsupport.HeadlessServerTest;
import net.minestom.server.MinecraftServer;
import net.minestom.server.event.EventDispatcher;
import net.minestom.server.event.player.PlayerPluginMessageEvent;
import net.minestom.server.network.NetworkBuffer;
import net.minestom.server.network.packet.server.common.PluginMessagePacket;
import net.minestom.server.network.player.GameProfile;
import org.junit.jupiter.api.Test;

import java.util.BitSet;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AnimatiumModTest extends HeadlessServerTest {

    /** Vidalia's {@code InfoPayload}: {@code Version.packedValue} as an int, then an optional dev string. */
    private static byte[] info(int major, int minor, int patch, String dev) {
        NetworkBuffer buf = NetworkBuffer.resizableBuffer(64, MinecraftServer.process());
        buf.write(NetworkBuffer.INT, (major << 8) | (minor << 16) | patch);
        buf.write(NetworkBuffer.BOOLEAN, dev != null);
        if (dev != null) buf.write(NetworkBuffer.STRING, dev);
        byte[] out = new byte[(int) buf.writeIndex()];
        buf.copyTo(0, out, 0, out.length);
        return out;
    }

    private static PolypPlayer handshake(CapturingConnection conn, byte[] info) {
        PolypPlayer p = new PolypPlayer(conn, new GameProfile(UUID.randomUUID(), "AnimTest"));
        p.compat().apply(Compat18.config(), p);
        EventDispatcher.call(new PlayerPluginMessageEvent(p, AnimatiumMod.INFO_CHANNEL, info));
        return p;
    }

    private static BitSet push(CapturingConnection conn) {
        PluginMessagePacket push = conn.sent.stream()
                .filter(PluginMessagePacket.class::isInstance).map(PluginMessagePacket.class::cast)
                .filter(m -> AnimatiumMod.SET_FEATURES_CHANNEL.equals(m.channel()))
                .reduce((a, b) -> b).orElseThrow();
        return BitSet.valueOf(push.data());
    }

    @Test
    void readsThePackedVersion() {
        assertEquals("4.5.0", AnimatiumMod.version(info(4, 5, 0, null)));
        assertEquals("4.5.1 abc123", AnimatiumMod.version(info(4, 5, 1, "abc123")));
        assertEquals("unknown", AnimatiumMod.version(new byte[]{1}));
    }

    @Test
    void sendsOnlyItsOwnBits() {
        var conn = new CapturingConnection();
        PolypPlayer p = handshake(conn, info(4, 5, 0, null));

        assertTrue(p.compat().mods().defers(Capability.SPRINT_SNEAK));
        assertTrue(push(conn).get(AnimatiumMod.bit(Capability.SPRINT_SNEAK)));
        assertEquals(-1, push(conn).nextSetBit(10), "nothing past its ten bits");
    }

    @Test
    void serverKeepsWhatItLacks() {
        PolypPlayer p = handshake(new CapturingConnection(), info(4, 5, 0, null));

        assertFalse(p.compat().mods().defers(Capability.SWIM_POSE_OFF));
        assertFalse(p.compat().mods().defers(Capability.LEGACY_FLUIDS));
        assertFalse(p.compat().mods().defers(Capability.IMPACT_PARTICLES), "the impact poof still comes from the server");
    }
}
