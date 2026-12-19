package io.github.term4.polyp.platform.clientmods.mods;

import io.github.term4.polyp.platform.clientmods.Capability;
import io.github.term4.polyp.platform.compatibility.Compat18;
import io.github.term4.polyp.platform.compatibility.CompatConfig;
import io.github.term4.polyp.platform.compatibility.SpectatorHud;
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
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PolypModTest extends HeadlessServerTest {

    private static byte[] bytes(Consumer<NetworkBuffer> write) {
        NetworkBuffer buf = NetworkBuffer.resizableBuffer(64, MinecraftServer.process());
        write.accept(buf);
        byte[] out = new byte[(int) buf.writeIndex()];
        buf.copyTo(0, out, 0, out.length);
        return out;
    }

    private static byte[] hello(Capability... offers) {
        return bytes(buf -> {
            buf.write(NetworkBuffer.STRING, "1.0.0");
            buf.write(NetworkBuffer.VAR_INT, PolypMod.PROTOCOL);
            buf.write(NetworkBuffer.STRING.list(), java.util.Arrays.stream(offers).map(Capability::id).toList());
            buf.write(NetworkBuffer.VAR_INT, 1);
            buf.write(NetworkBuffer.STRING, "animatium");
            buf.write(NetworkBuffer.STRING, "4.5");
        });
    }

    private static byte[] ack(int seq, Capability... applied) {
        return bytes(buf -> {
            buf.write(NetworkBuffer.VAR_INT, seq);
            buf.write(NetworkBuffer.STRING.list(), java.util.Arrays.stream(applied).map(Capability::id).toList());
        });
    }

    private record Want(int seq, Set<String> ids) {}

    private static Want lastWant(CapturingConnection conn) {
        PluginMessagePacket msg = conn.sent.stream()
                .filter(PluginMessagePacket.class::isInstance).map(PluginMessagePacket.class::cast)
                .filter(m -> PolypMod.WANT.equals(m.channel()))
                .reduce((a, b) -> b).orElseThrow();
        NetworkBuffer buf = NetworkBuffer.wrap(msg.data(), 0, msg.data().length);
        int seq = buf.read(NetworkBuffer.VAR_INT);
        Set<String> ids = new HashSet<>();
        int n = buf.read(NetworkBuffer.VAR_INT);
        for (int i = 0; i < n; i++) {
            ids.add(buf.read(NetworkBuffer.STRING));
            assertEquals(0, buf.read(NetworkBuffer.VAR_INT), "no parameters yet");
        }
        return new Want(seq, ids);
    }

    private static PolypPlayer player(CapturingConnection conn) {
        PolypPlayer p = new PolypPlayer(conn, new GameProfile(UUID.randomUUID(), "ModTest"));
        p.compat().apply(Compat18.config(), p);
        return p;
    }

    private static void message(PolypPlayer p, String channel, byte[] data) {
        EventDispatcher.call(new PlayerPluginMessageEvent(p, channel, data));
    }

    @Test
    void ackHandsItOver() {
        var conn = new CapturingConnection();
        PolypPlayer p = player(conn);
        message(p, PolypMod.HELLO, hello(Capability.SPRINT_SNEAK, Capability.IMPACT_PARTICLES));

        Want want = lastWant(conn);
        assertEquals(Set.of("sprint_sneak"), want.ids());
        assertFalse(p.compat().mods().defers(Capability.SPRINT_SNEAK), "not before the ack");
        assertEquals(CompatConfig.SPRINT_STRIP, p.compat().lever(CompatConfig.SPRINT_SNEAK));
        assertTrue(p.compat().mods().defers(Capability.IMPACT_PARTICLES), "a trait needs no ack");

        message(p, PolypMod.ACK, ack(want.seq(), Capability.SPRINT_SNEAK));
        assertTrue(p.compat().mods().defers(Capability.SPRINT_SNEAK));
        assertEquals(Capability.SPRINT_SNEAK, p.compat().lever(CompatConfig.SPRINT_SNEAK).capability());
    }

    @Test
    void staleAckIgnored() {
        var conn = new CapturingConnection();
        PolypPlayer p = player(conn);
        message(p, PolypMod.HELLO, hello(Capability.SPRINT_SNEAK));
        message(p, PolypMod.ACK, ack(lastWant(conn).seq() - 1, Capability.SPRINT_SNEAK));
        assertFalse(p.compat().mods().defers(Capability.SPRINT_SNEAK));
    }

    @Test
    void oursOutranksAnimatium() {
        var conn = new CapturingConnection();
        PolypPlayer p = player(conn);
        message(p, AnimatiumMod.INFO_CHANNEL, bytes(buf -> {
            buf.write(NetworkBuffer.INT, (4 << 8) | (5 << 16));
            buf.write(NetworkBuffer.BOOLEAN, false);
        }));
        message(p, PolypMod.HELLO, hello(Capability.SPRINT_SNEAK));

        assertEquals(Set.of("sprint_sneak"), lastWant(conn).ids());
        PluginMessagePacket push = conn.sent.stream()
                .filter(PluginMessagePacket.class::isInstance).map(PluginMessagePacket.class::cast)
                .filter(m -> AnimatiumMod.SET_FEATURES_CHANNEL.equals(m.channel()))
                .reduce((a, b) -> b).orElseThrow();
        BitSet bits = BitSet.valueOf(push.data());
        assertFalse(bits.get(AnimatiumMod.bit(Capability.SPRINT_SNEAK)), "Animatium is told to leave it");
        assertTrue(bits.get(AnimatiumMod.bit(Capability.SPRINT_ITEM_USE)), "what ours lacks stays Animatium's");
    }

    @Test
    void hudAskedOfTheMod() {
        var conn = new CapturingConnection();
        PolypPlayer p = player(conn);
        message(p, PolypMod.HELLO, hello(Capability.HUD_BARS_OFF));
        assertFalse(lastWant(conn).ids().contains("hud_bars_off"));

        SpectatorHud.hide(p);
        assertTrue(lastWant(conn).ids().contains("hud_bars_off"));
        SpectatorHud.show(p);
        assertFalse(lastWant(conn).ids().contains("hud_bars_off"));
    }

    @Test
    void unknownIdsSkipped() {
        var conn = new CapturingConnection();
        PolypPlayer p = player(conn);
        message(p, PolypMod.HELLO, bytes(buf -> {
            buf.write(NetworkBuffer.STRING, "2.0.0");
            buf.write(NetworkBuffer.VAR_INT, 2);
            buf.write(NetworkBuffer.STRING.list(), List.of("from_the_future", "sprint_sneak"));
            buf.write(NetworkBuffer.VAR_INT, 0);
        }));
        assertEquals(Set.of(Capability.SPRINT_SNEAK), p.compat().mods().session("polyp").offers());
    }
}
