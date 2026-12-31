package io.github.term4.polyp.platform.clientmods.mods;

import io.github.term4.polyp.platform.clientmods.Capability;
import io.github.term4.polyp.platform.compatibility.Compat18;
import io.github.term4.polyp.platform.player.PolypPlayer;
import io.github.term4.polyp.testsupport.CapturingConnection;
import io.github.term4.polyp.testsupport.HeadlessServerTest;
import io.github.term4.polyp.testsupport.TestMods;
import net.minestom.server.event.EventDispatcher;
import net.minestom.server.event.player.PlayerPluginMessageEvent;
import net.minestom.server.network.NetworkBuffer;
import net.minestom.server.network.packet.server.common.PluginMessagePacket;
import net.minestom.server.network.player.GameProfile;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class OneClientModTest extends HeadlessServerTest {

    private static final String MISS = "combat.disable-miss-penalty", BLOCK_MISS = "combat.disable-block-miss-penalty",
            DIG = "combat.allow-dig-and-use";

    private final CapturingConnection conn = new CapturingConnection();

    private PolypPlayer player(Capability... wanted) {
        PolypPlayer p = new PolypPlayer(conn, new GameProfile(UUID.randomUUID(), "OneTest"));
        p.compat().apply(Compat18.config().toBuilder().modCapabilities(wanted).build(), p);
        return p;
    }

    private static void hello(PolypPlayer p) {
        tell(p, NetworkBuffer.makeArray(out -> {
            out.write(NetworkBuffer.VAR_INT, 0);
            out.write(NetworkBuffer.VAR_INT, 2);
            out.write(NetworkBuffer.STRING, "1.4.0");
            out.write(NetworkBuffer.STRING, "1.21.11");
        }));
    }

    private static void offer(PolypPlayer p, String... keys) {
        tell(p, NetworkBuffer.makeArray(out -> {
            out.write(NetworkBuffer.VAR_INT, 1);
            out.write(NetworkBuffer.STRING.list(4096), List.of(keys));
        }));
    }

    private static void tell(PolypPlayer p, byte[] data) {
        EventDispatcher.call(new PlayerPluginMessageEvent(p, OneClientMod.CHANNEL, data));
    }

    private List<byte[]> told() {
        return conn.sent.stream().filter(PluginMessagePacket.class::isInstance).map(PluginMessagePacket.class::cast)
                .filter(m -> OneClientMod.CHANNEL.equals(m.channel())).map(PluginMessagePacket::data).toList();
    }

    /** The last options sent; false is a reset. */
    private Map<String, Boolean> options() {
        NetworkBuffer in = NetworkBuffer.wrap(told().getLast(), 0, told().getLast().length);
        assertEquals(1, in.read(NetworkBuffer.VAR_INT));
        Map<String, Boolean> out = new HashMap<>();
        for (int i = in.read(NetworkBuffer.VAR_INT); i > 0; i--) {
            String key = in.read(NetworkBuffer.STRING);
            out.put(key, in.read(NetworkBuffer.BYTE) == 1 && in.read(NetworkBuffer.BOOLEAN));
        }
        assertEquals(0, in.readableBytes());
        return out;
    }

    @Test
    void welcomesFirst() {
        PolypPlayer p = player(Capability.MISS_PENALTY);
        hello(p);
        assertEquals("[0, 2, 5, 112, 111, 108, 121, 112]", Arrays.toString(told().getFirst()));
        assertNull(p.compat().mods().session("oneclient"), "nothing offered yet");
        offer(p, MISS, BLOCK_MISS, DIG, "hud.fps.enabled");
        assertEquals("1.4.0", p.compat().mods().session("oneclient").version());
    }

    @Test
    void sendsWhatIsWanted() {
        PolypPlayer p = player(Capability.MISS_PENALTY);
        hello(p);
        offer(p, MISS, BLOCK_MISS, DIG);
        assertEquals(Map.of(MISS, true, BLOCK_MISS, true, DIG, false), options());
        assertTrue(p.compat().mods().defers(Capability.MISS_PENALTY));
    }

    @Test
    void digAndUseIsOneSwitch() {
        PolypPlayer half = player(Capability.MINING_ITEM_USE);
        hello(half);
        offer(half, DIG);
        assertFalse(options().get(DIG));
        assertFalse(half.compat().mods().defers(Capability.MINING_ITEM_USE));

        PolypPlayer both = player(Capability.MINING_ITEM_USE, Capability.LEFT_CLICK_ITEM_USE);
        hello(both);
        offer(both, DIG);
        assertTrue(options().get(DIG));
        assertTrue(both.compat().mods().defers(Capability.MINING_ITEM_USE));
    }

    @Test
    void anotherModGoesFirst() {
        PolypPlayer p = player(Capability.MISS_PENALTY);
        p.compat().mods().attach(TestMods.session("cuttlefish", 10, true, Capability.MISS_PENALTY));
        hello(p);
        offer(p, MISS, BLOCK_MISS, DIG);
        assertEquals(Map.of(MISS, false, BLOCK_MISS, false, DIG, false), options());
        assertEquals("cuttlefish", p.compat().mods().provider(Capability.MISS_PENALTY).mod().id());
    }

    @Test
    void refusesNonsense() {
        PolypPlayer p = player(Capability.MISS_PENALTY);
        tell(p, new byte[]{1, 127});
        tell(p, new byte[]{});
        assertNull(p.compat().mods().session("oneclient"));
    }
}
