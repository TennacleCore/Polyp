package io.github.term4.polyp.platform.clientmods.mods;

import io.github.term4.polyp.Polyp;
import io.github.term4.polyp.config.KeySet;
import io.github.term4.polyp.platform.clientmods.Capability;
import io.github.term4.polyp.platform.clientmods.ModContext;
import io.github.term4.polyp.platform.clientmods.ModProfile;
import io.github.term4.polyp.platform.clientmods.ClientMod;
import io.github.term4.polyp.platform.clientmods.ClientMods;
import io.github.term4.polyp.platform.clientmods.ModSession;
import io.github.term4.polyp.platform.compatibility.Compat18;
import io.github.term4.polyp.platform.compatibility.CompatConfig;
import io.github.term4.polyp.platform.compatibility.CompatState;
import io.github.term4.polyp.platform.compatibility.SpectatorHud;
import io.github.term4.polyp.platform.player.PolypPlayer;
import io.github.term4.polyp.testsupport.CapturingConnection;
import io.github.term4.polyp.testsupport.HeadlessServerTest;
import io.github.term4.polyp.tracking.ClientInfoTracker;
import net.kyori.adventure.key.Key;
import net.minestom.server.MinecraftServer;
import net.minestom.server.entity.Player;
import net.minestom.server.event.EventDispatcher;
import net.minestom.server.event.player.PlayerPluginMessageEvent;
import net.minestom.server.component.DataComponents;
import net.minestom.server.item.ItemStack;
import net.minestom.server.item.Material;
import net.minestom.server.network.NetworkBuffer;
import net.minestom.server.network.packet.server.common.PluginMessagePacket;
import net.minestom.server.network.packet.server.play.WindowItemsPacket;
import net.minestom.server.network.player.GameProfile;
import org.jetbrains.annotations.NotNull;
import org.junit.jupiter.api.Test;

import java.util.BitSet;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ProtocolModTest extends HeadlessServerTest {

    private static final ProtocolMod CUTTLEFISH = ProtocolMod.cuttlefish();

    private static byte[] bytes(Consumer<NetworkBuffer> write) {
        NetworkBuffer buf = NetworkBuffer.resizableBuffer(64, MinecraftServer.process());
        write.accept(buf);
        byte[] out = new byte[(int) buf.writeIndex()];
        buf.copyTo(0, out, 0, out.length);
        return out;
    }

    private static byte[] hello(Capability... offers) {
        return hello("1.0.0", offers);
    }

    private static byte[] hello(String version, Capability... offers) {
        return bytes(buf -> {
            buf.write(NetworkBuffer.STRING, version);
            buf.write(NetworkBuffer.VAR_INT, ProtocolMod.PROTOCOL);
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

    private record Want(int seq, Set<String> ids, List<String> required) {}

    private static Want lastWant(CapturingConnection conn) { return lastWant(conn, CUTTLEFISH.want()); }

    private static Want lastWant(CapturingConnection conn, String channel) {
        PluginMessagePacket msg = conn.sent.stream()
                .filter(PluginMessagePacket.class::isInstance).map(PluginMessagePacket.class::cast)
                .filter(m -> channel.equals(m.channel()))
                .reduce((a, b) -> b).orElseThrow();
        NetworkBuffer buf = NetworkBuffer.wrap(msg.data(), 0, msg.data().length);
        int seq = buf.read(NetworkBuffer.VAR_INT);
        Set<String> ids = new HashSet<>();
        int n = buf.read(NetworkBuffer.VAR_INT);
        for (int i = 0; i < n; i++) {
            ids.add(buf.read(NetworkBuffer.STRING));
            assertEquals(0, buf.read(NetworkBuffer.VAR_INT), "no parameters yet");
        }
        return new Want(seq, ids, buf.read(NetworkBuffer.STRING.list()));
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
        message(p, CUTTLEFISH.hello(), hello(Capability.SPRINT_SNEAK, Capability.LEGACY_ANIMATIONS));

        Want want = lastWant(conn);
        assertEquals(Set.of("sprint_sneak"), want.ids());
        assertFalse(p.compat().mods().defers(Capability.SPRINT_SNEAK), "not before the ack");
        assertEquals(CompatConfig.SPRINT_STRIP, p.compat().lever(CompatConfig.SPRINT_SNEAK));
        assertTrue(p.compat().mods().defers(Capability.LEGACY_ANIMATIONS), "a trait needs no ack");

        message(p, CUTTLEFISH.ack(), ack(want.seq(), Capability.SPRINT_SNEAK));
        assertTrue(p.compat().mods().defers(Capability.SPRINT_SNEAK));
        assertEquals(Capability.SPRINT_SNEAK, p.compat().lever(CompatConfig.SPRINT_SNEAK).capability());
    }

    @Test
    void ackResendsStampedItems() {
        var conn = new CapturingConnection();
        PolypPlayer p = player(conn);
        p.getInventory().setItemStack(0, ItemStack.of(Material.COMPASS));
        message(p, CUTTLEFISH.hello(), hello(Capability.PICK_MARGIN));
        assertTrue(p.compat().stampsAttackRange(), "stamped until the ack");

        PluginMessagePacket want = conn.sent.stream().filter(PluginMessagePacket.class::isInstance).map(PluginMessagePacket.class::cast)
                .filter(m -> CUTTLEFISH.want().equals(m.channel())).reduce((a, b) -> b).orElseThrow();
        int seq = NetworkBuffer.wrap(want.data(), 0, want.data().length).read(NetworkBuffer.VAR_INT);
        conn.sent.clear();
        message(p, CUTTLEFISH.ack(), ack(seq, Capability.PICK_MARGIN));
        assertFalse(p.compat().stampsAttackRange());
        WindowItemsPacket resent = conn.sent.stream().filter(WindowItemsPacket.class::isInstance)
                .map(WindowItemsPacket.class::cast).reduce((a, b) -> b).orElseThrow(() -> new AssertionError("no re-send"));
        assertNull(resent.items().get(36).get(DataComponents.ATTACK_RANGE));
    }

    @Test
    void staleAckIgnored() {
        var conn = new CapturingConnection();
        PolypPlayer p = player(conn);
        message(p, CUTTLEFISH.hello(), hello(Capability.SPRINT_SNEAK));
        message(p, CUTTLEFISH.ack(), ack(lastWant(conn).seq() - 1, Capability.SPRINT_SNEAK));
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
        message(p, CUTTLEFISH.hello(), hello(Capability.SPRINT_SNEAK));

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
        message(p, CUTTLEFISH.hello(), hello(Capability.HUD_BARS_OFF));
        assertFalse(lastWant(conn).ids().contains("hud_bars_off"));

        SpectatorHud.hide(p);
        assertTrue(lastWant(conn).ids().contains("hud_bars_off"));
        SpectatorHud.show(p);
        assertFalse(lastWant(conn).ids().contains("hud_bars_off"));
    }

    @Test
    void theirModCompetes() {
        ProtocolMod theirs = new ProtocolMod("theirmod", 5);
        Polyp.getInstance().clientMods().register(theirs);
        var conn = new CapturingConnection();
        PolypPlayer p = player(conn);
        message(p, CUTTLEFISH.hello(), hello(Capability.SPRINT_SNEAK));
        message(p, theirs.hello(), hello(Capability.SPRINT_SNEAK, Capability.SPRINT_ITEM_USE));
        assertEquals(Set.of("sprint_sneak"), lastWant(conn).ids());
        assertEquals(Set.of("sprint_item_use"), lastWant(conn, theirs.want()).ids());

        Polyp.getInstance().clientMods().order(q -> q == p ? Map.of(Capability.SPRINT_SNEAK, List.of("theirmod")) : Map.of());
        Polyp.getInstance().clientMods().apply(p);
        assertEquals(Set.of(), lastWant(conn).ids());
        assertEquals(Set.of("sprint_sneak", "sprint_item_use"), lastWant(conn, theirs.want()).ids());
    }

    @Test
    void sharedChannelRefused() {
        ClientMods mods = new ClientMods(new ClientInfoTracker(false));
        mods.register(new AnimatiumMod());
        ClientMod squatter = new ClientMod() {
            @Override public @NotNull String id() { return "squatter"; }
            @Override public int priority(@NotNull Capability c) { return 0; }
            @Override public @NotNull Set<String> channels() { return Set.of(AnimatiumMod.INFO_CHANNEL); }
            @Override public ModSession handshake(@NotNull Player player, @NotNull String channel, byte @NotNull [] data) { return null; }
        };
        assertThrows(IllegalArgumentException.class, () -> mods.register(squatter));
        assertThrows(IllegalArgumentException.class, () -> new ProtocolMod("Their Mod", 1));
    }

    @Test
    void wireChannelNamed() {
        var conn = new CapturingConnection();
        PolypPlayer p = player(conn);
        message(p, CUTTLEFISH.hello(), hello(Capability.VELOCITY_SHORTS, Capability.SPRINT_SNEAK));
        ModSession s = p.compat().mods().session(ProtocolMod.CUTTLEFISH);
        assertEquals("cuttlefish:velocity_shorts", s.channel(Capability.VELOCITY_SHORTS));
        assertNull(s.channel(Capability.SPRINT_SNEAK));
    }

    private static byte[] refusal(byte[] message) {
        byte[] out = java.util.Arrays.copyOf(message, message.length + 1);
        out[message.length] = 1;
        return out;
    }

    @Test
    void refuserBarred() {
        CompatConfig needs = Compat18.config().toBuilder().requiredRules(KeySet.only(Key.key("sprint_sneak"))).build();
        PolypPlayer p = player(new CapturingConnection());
        assertNull(p.compat().barred(needs), "no mod is no refusal");
        message(p, CUTTLEFISH.hello(), hello(Capability.SPRINT_SNEAK));
        assertNull(p.compat().barred(needs));

        message(p, CUTTLEFISH.hello(), refusal(hello(Capability.SPRINT_SNEAK)));
        assertEquals(CompatState.Barred.REFUSES, p.compat().barred(needs));
        assertNull(p.compat().barred(Compat18.config()), "nothing required");
        assertNull(p.compat().barred(CompatConfig.builder(needs).restrictSprintSneak(false).build()), "required, but not asked for");
        p.compat().protocol(47);
        assertNull(p.compat().barred(needs), "a 1.8 client plays by it already");
    }

    @Test
    void modlessBarred() {
        CompatConfig needs = Compat18.config().toBuilder().requiredRules(KeySet.only(Key.key("sprint_sneak"))).requiresMod(true).build();
        PolypPlayer p = player(new CapturingConnection());
        assertEquals(CompatState.Barred.LACKS, p.compat().barred(needs));
        message(p, CUTTLEFISH.hello(), hello(Capability.SPRINT_ITEM_USE));
        assertEquals(CompatState.Barred.LACKS, p.compat().barred(needs), "a mod without the rule");
        message(p, CUTTLEFISH.hello(), hello(Capability.SPRINT_SNEAK));
        assertNull(p.compat().barred(needs));
        p.compat().protocol(47);
        message(p, CUTTLEFISH.hello(), hello());
        assertNull(p.compat().barred(needs));
    }

    @Test
    void requiredNamedInTheWant() {
        var conn = new CapturingConnection();
        PolypPlayer p = player(conn);
        p.compat().apply(Compat18.config().toBuilder().requiredRules(KeySet.except(Key.key("sprint_item_use"))).build(), p);
        message(p, CUTTLEFISH.hello(), hello(Capability.SPRINT_SNEAK, Capability.SPRINT_ITEM_USE));
        Want want = lastWant(conn);
        assertEquals(Set.of("sprint_sneak", "sprint_item_use"), want.ids());
        assertEquals(List.of("sprint_sneak"), want.required());
    }

    @Test
    void unknownIdsSkipped() {
        var conn = new CapturingConnection();
        PolypPlayer p = player(conn);
        message(p, CUTTLEFISH.hello(), bytes(buf -> {
            buf.write(NetworkBuffer.STRING, "2.0.0");
            buf.write(NetworkBuffer.VAR_INT, 2);
            buf.write(NetworkBuffer.STRING.list(), List.of("from_the_future", "sprint_sneak"));
            buf.write(NetworkBuffer.VAR_INT, 0);
        }));
        assertEquals(Set.of(Capability.SPRINT_SNEAK), p.compat().mods().session(ProtocolMod.CUTTLEFISH).offers());
    }

    @Test
    void choicesOfferedAndPickReported() {
        var conn = new CapturingConnection();
        PolypPlayer p = player(conn);
        p.compat().apply(Compat18.config().toBuilder()
                .modChoices(Map.of(Capability.LEGACY_SNEAK_HEIGHT, Map.of("ease", List.of(0.0, 0.4)))).build(), p);
        message(p, CUTTLEFISH.hello(), hello(Capability.LEGACY_SNEAK_HEIGHT));

        PluginMessagePacket msg = conn.sent.stream().filter(PluginMessagePacket.class::isInstance).map(PluginMessagePacket.class::cast)
                .filter(m -> CUTTLEFISH.want().equals(m.channel())).reduce((a, b) -> b).orElseThrow();
        NetworkBuffer buf = NetworkBuffer.wrap(msg.data(), 0, msg.data().length);
        int seq = buf.read(NetworkBuffer.VAR_INT);
        assertEquals(1, buf.read(NetworkBuffer.VAR_INT));
        assertEquals("legacy_sneak_height", buf.read(NetworkBuffer.STRING));
        assertEquals(0, buf.read(NetworkBuffer.VAR_INT));
        buf.read(NetworkBuffer.STRING.list());
        assertEquals(1, buf.read(NetworkBuffer.VAR_INT));
        assertEquals("legacy_sneak_height", buf.read(NetworkBuffer.STRING));
        assertEquals(1, buf.read(NetworkBuffer.VAR_INT));
        assertEquals("ease", buf.read(NetworkBuffer.STRING));
        assertEquals(List.of(0.0, 0.4), buf.read(NetworkBuffer.DOUBLE.list()));

        message(p, CUTTLEFISH.ack(), bytes(out -> {
            out.write(NetworkBuffer.VAR_INT, seq);
            out.write(NetworkBuffer.STRING.list(), List.of("legacy_sneak_height"));
            out.write(NetworkBuffer.BOOLEAN, false);
            out.write(NetworkBuffer.VAR_INT, 1);
            out.write(NetworkBuffer.STRING, "legacy_sneak_height");
            out.write(NetworkBuffer.VAR_INT, 1);
            out.write(NetworkBuffer.STRING, "ease");
            out.write(NetworkBuffer.DOUBLE, 0.4);
        }));
        assertEquals(Map.of("ease", 0.4), p.compat().mods().running(Capability.LEGACY_SNEAK_HEIGHT));
    }

    @Test
    void profileOffered() {
        var conn = new CapturingConnection();
        PolypPlayer p = player(conn);
        message(p, CUTTLEFISH.hello(), hello(Capability.SPRINT_SNEAK));
        assertTrue(Polyp.getInstance().clientMods().offerProfile(p, "Net", Map.of("fog", "1.8")));
        PluginMessagePacket msg = conn.sent.stream().filter(PluginMessagePacket.class::isInstance).map(PluginMessagePacket.class::cast)
                .filter(m -> CUTTLEFISH.profile().equals(m.channel())).reduce((a, b) -> b).orElseThrow();
        assertArrayEquals(bytes(buf -> {
            buf.write(NetworkBuffer.STRING, "Net");
            buf.write(NetworkBuffer.VAR_INT, 1);
            buf.write(NetworkBuffer.STRING, "fog");
            buf.write(NetworkBuffer.STRING, "1.8");
        }), msg.data());
    }

    @Test
    void contextAndProfilesSent() {
        var conn = new CapturingConnection();
        PolypPlayer p = player(conn);
        p.compat().apply(Compat18.config().toBuilder()
                .modContext(new ModContext("bridge", "Bridge", ModContext.Era.LEGACY_18, "Net 1.8")).build(), p);
        Polyp.getInstance().clientMods().profiles(who -> who == p
                ? List.of(new ModProfile("Net 1.8", ModContext.Era.LEGACY_18, Map.of("fog", "1.7"))) : List.of());
        message(p, CUTTLEFISH.hello(), hello(Capability.SPRINT_SNEAK));

        List<PluginMessagePacket> sent = conn.sent.stream().filter(PluginMessagePacket.class::isInstance).map(PluginMessagePacket.class::cast).toList();
        int listed = -1, wanted = -1;
        for (int i = 0; i < sent.size(); i++) {
            if (sent.get(i).channel().equals(CUTTLEFISH.profiles())) listed = i;
            if (sent.get(i).channel().equals(CUTTLEFISH.want())) wanted = i;
        }
        assertTrue(listed >= 0 && listed < wanted, "the list goes out before the want");
        assertArrayEquals(bytes(buf -> {
            buf.write(NetworkBuffer.VAR_INT, 1);
            buf.write(NetworkBuffer.STRING, "Net 1.8");
            buf.write(NetworkBuffer.STRING, "1.8");
            buf.write(NetworkBuffer.VAR_INT, 1);
            buf.write(NetworkBuffer.STRING, "fog");
            buf.write(NetworkBuffer.STRING, "1.7");
        }), sent.get(listed).data());

        byte[] want = sent.get(wanted).data();
        NetworkBuffer buf = NetworkBuffer.wrap(want, 0, want.length);
        buf.read(NetworkBuffer.VAR_INT);
        for (int n = buf.read(NetworkBuffer.VAR_INT); n > 0; n--) {
            buf.read(NetworkBuffer.STRING);
            assertEquals(0, buf.read(NetworkBuffer.VAR_INT));
        }
        buf.read(NetworkBuffer.STRING.list());
        assertEquals(0, buf.read(NetworkBuffer.VAR_INT));
        assertTrue(buf.read(NetworkBuffer.BOOLEAN));
        assertEquals("bridge", buf.read(NetworkBuffer.STRING));
        assertEquals("Bridge", buf.read(NetworkBuffer.STRING));
        assertEquals("1.8", buf.read(NetworkBuffer.STRING));
        assertEquals("Net 1.8", buf.read(NetworkBuffer.STRING));

        long lists = conn.sent.stream().filter(m -> m instanceof PluginMessagePacket pm && pm.channel().equals(CUTTLEFISH.profiles())).count();
        Polyp.getInstance().clientMods().apply(p);
        assertEquals(lists, conn.sent.stream().filter(m -> m instanceof PluginMessagePacket pm && pm.channel().equals(CUTTLEFISH.profiles())).count(),
                "an unchanged list isn't sent again");
    }

    @Test
    void gamesListed() {
        var conn = new CapturingConnection();
        PolypPlayer p = player(conn);
        Polyp.getInstance().clientMods().games(who -> who == p ? List.of(new ModContext("bridge", "Bridge", ModContext.Era.LEGACY_18),
                new ModContext("arcade", "Arcade", ModContext.Era.CUSTOM, null, new ModContext.Family("party", "Party"), 0xE0457B)) : List.of());
        message(p, CUTTLEFISH.hello(), hello(Capability.SPRINT_SNEAK));
        assertArrayEquals(bytes(buf -> {
            buf.write(NetworkBuffer.VAR_INT, 2);
            for (String field : List.of("bridge", "Bridge", "1.8", "", "", "", "arcade", "Arcade", "custom", "", "party", "Party")) buf.write(NetworkBuffer.STRING, field);
            buf.write(NetworkBuffer.VAR_INT, ModContext.NO_COLOR);
            buf.write(NetworkBuffer.VAR_INT, 0xE0457B);
        }), games(conn).getLast().data());
        Polyp.getInstance().clientMods().apply(p);
        assertEquals(1, games(conn).size(), "an unchanged list isn't sent again");

        var old = new CapturingConnection();
        PolypPlayer before = player(old);
        Polyp.getInstance().clientMods().games(who -> who == before ? List.of(new ModContext("bridge", "Bridge", ModContext.Era.LEGACY_18)) : List.of());
        message(before, CUTTLEFISH.hello(), bytes(buf -> {
            buf.write(NetworkBuffer.STRING, "0.9.0");
            buf.write(NetworkBuffer.VAR_INT, ProtocolMod.CONTEXTS);
            buf.write(NetworkBuffer.STRING.list(), List.of("sprint_sneak"));
            buf.write(NetworkBuffer.VAR_INT, 0);
        }));
        assertTrue(games(old).isEmpty(), "a mod from before has no games channel");
    }

    private static List<PluginMessagePacket> games(CapturingConnection conn) {
        return conn.sent.stream().filter(PluginMessagePacket.class::isInstance).map(PluginMessagePacket.class::cast)
                .filter(m -> CUTTLEFISH.games().equals(m.channel())).toList();
    }

    @Test
    void oldModGetsNoContext() {
        var conn = new CapturingConnection();
        PolypPlayer p = player(conn);
        p.compat().apply(Compat18.config().toBuilder()
                .modContext(new ModContext("bridge", "Bridge", ModContext.Era.LEGACY_18)).build(), p);
        message(p, CUTTLEFISH.hello(), bytes(buf -> {
            buf.write(NetworkBuffer.STRING, "0.9.0");
            buf.write(NetworkBuffer.VAR_INT, 2);
            buf.write(NetworkBuffer.STRING.list(), List.of("sprint_sneak"));
            buf.write(NetworkBuffer.VAR_INT, 0);
        }));
        PluginMessagePacket msg = conn.sent.stream().filter(PluginMessagePacket.class::isInstance).map(PluginMessagePacket.class::cast)
                .filter(m -> CUTTLEFISH.want().equals(m.channel())).reduce((a, b) -> b).orElseThrow();
        NetworkBuffer buf = NetworkBuffer.wrap(msg.data(), 0, msg.data().length);
        buf.read(NetworkBuffer.VAR_INT);
        for (int n = buf.read(NetworkBuffer.VAR_INT); n > 0; n--) {
            buf.read(NetworkBuffer.STRING);
            buf.read(NetworkBuffer.VAR_INT);
        }
        buf.read(NetworkBuffer.STRING.list());
        buf.read(NetworkBuffer.VAR_INT);
        assertEquals(0, buf.readableBytes());
    }
}
