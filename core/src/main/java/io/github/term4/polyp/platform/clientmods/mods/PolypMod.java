package io.github.term4.polyp.platform.clientmods.mods;

import io.github.term4.polyp.platform.clientmods.Capability;
import io.github.term4.polyp.platform.clientmods.ClientMod;
import io.github.term4.polyp.platform.clientmods.ModSession;
import net.minestom.server.MinecraftServer;
import net.minestom.server.entity.Player;
import net.minestom.server.network.NetworkBuffer;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Our own mod (docs/client-mod.md). It lists what it offers by capability id, and a capability counts as handed
 * over only once the client acks the want that carried it.
 */
public final class PolypMod implements ClientMod {

    /** {@code String} mod version, {@code VarInt} protocol, capability ids, then {@code (id, version)} of mods beside it. */
    public static final String HELLO = "polyp:hello";
    /** {@code VarInt} seq, then per capability its id and {@code (String, Double)} parameters. */
    public static final String WANT = "polyp:want";
    /** {@code VarInt} seq, then the ids it applied. */
    public static final String ACK = "polyp:ack";
    public static final int PROTOCOL = 1;
    /** Above Animatium's 0 for any capability both offer. */
    public static final int PRIORITY = 10;

    @Override public @NotNull String id() { return "polyp"; }

    @Override public int priority(@NotNull Capability capability) { return PRIORITY; }

    @Override public @NotNull Set<String> channels() { return Set.of(HELLO, ACK); }

    @Override
    public @Nullable ModSession handshake(@NotNull Player player, @NotNull String channel, byte @NotNull [] data) {
        if (!HELLO.equals(channel)) return null;
        try {
            NetworkBuffer buf = NetworkBuffer.wrap(data, 0, data.length);
            String version = buf.read(NetworkBuffer.STRING);
            int protocol = buf.read(NetworkBuffer.VAR_INT);
            if (protocol < 1) return null;
            Set<Capability> offers = new HashSet<>();
            for (String id : buf.read(NetworkBuffer.STRING.list())) {
                Capability c = Capability.byId(id);
                if (c != null) offers.add(c); // a newer mod's ids mean nothing here
            }
            Map<String, String> beside = new HashMap<>();
            int mods = buf.read(NetworkBuffer.VAR_INT);
            for (int i = 0; i < mods; i++) beside.put(buf.read(NetworkBuffer.STRING), buf.read(NetworkBuffer.STRING));
            return new Session(this, version, protocol, Set.copyOf(offers), Map.copyOf(beside));
        } catch (RuntimeException malformed) {
            return null;
        }
    }

    public static final class Session implements ModSession {
        private final PolypMod mod;
        private final String version;
        private final int protocol;
        private final Set<Capability> offers;
        private final Map<String, String> beside;
        private int seq;
        private volatile Set<Capability> wanted = Set.of();
        private volatile Set<Capability> acked = Set.of();

        Session(PolypMod mod, String version, int protocol, Set<Capability> offers, Map<String, String> beside) {
            this.mod = mod;
            this.version = version;
            this.protocol = protocol;
            this.offers = offers;
            this.beside = beside;
        }

        @Override public @NotNull ClientMod mod() { return mod; }
        @Override public @NotNull String version() { return version; }
        @Override public @NotNull Set<Capability> offers() { return offers; }
        @Override public boolean advertised() { return true; }

        public int protocol() { return protocol; }

        /** Other mods the client runs, by id, with their versions. */
        public @NotNull Map<String, String> beside() { return beside; }

        @Override
        public synchronized void send(@NotNull Player player, @NotNull Set<Capability> on) {
            wanted = Set.copyOf(on);
            // a dropped capability stops counting at once; an added one waits for the ack
            Set<Capability> kept = new HashSet<>(acked);
            kept.retainAll(on);
            acked = Set.copyOf(kept);
            NetworkBuffer buf = NetworkBuffer.resizableBuffer(64, MinecraftServer.process());
            buf.write(NetworkBuffer.VAR_INT, ++seq);
            buf.write(NetworkBuffer.VAR_INT, on.size());
            for (Capability c : on) {
                buf.write(NetworkBuffer.STRING, c.id());
                buf.write(NetworkBuffer.VAR_INT, 0);
            }
            byte[] out = new byte[(int) buf.writeIndex()];
            buf.copyTo(0, out, 0, out.length);
            player.sendPluginMessage(WANT, out);
        }

        @Override
        public boolean applied(@NotNull Capability capability) {
            return capability.kind() == Capability.Kind.TRAIT ? offers.contains(capability) : acked.contains(capability);
        }

        @Override
        public synchronized boolean receive(@NotNull String channel, byte @NotNull [] data) {
            if (!ACK.equals(channel)) return false;
            try {
                NetworkBuffer buf = NetworkBuffer.wrap(data, 0, data.length);
                if (buf.read(NetworkBuffer.VAR_INT) != seq) return false; // answers a want already replaced
                List<String> ids = buf.read(NetworkBuffer.STRING.list());
                Set<Capability> applied = new HashSet<>();
                for (String id : ids) {
                    Capability c = Capability.byId(id);
                    if (c != null && wanted.contains(c)) applied.add(c);
                }
                acked = Set.copyOf(applied);
                return true;
            } catch (RuntimeException malformed) {
                return false;
            }
        }
    }
}
