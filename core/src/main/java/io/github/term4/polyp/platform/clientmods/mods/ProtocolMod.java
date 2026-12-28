package io.github.term4.polyp.platform.clientmods.mods;

import io.github.term4.polyp.platform.clientmods.Capability;
import io.github.term4.polyp.platform.clientmods.ClientMod;
import io.github.term4.polyp.platform.clientmods.ModContext;
import io.github.term4.polyp.platform.clientmods.ModProfile;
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
import java.util.function.ToIntFunction;
import java.util.regex.Pattern;

/**
 * The capability protocol (docs/client-mod.md), under any mod's namespace: the mod lists what it offers by capability
 * id, and a capability counts as handed over only once the client acks the want that carried it. Channels are
 * {@code <namespace>:hello}, {@code :want} and {@code :ack}.
 */
public final class ProtocolMod implements ClientMod {

    public static final String CUTTLEFISH = "cuttlefish";
    public static final int PROTOCOL = 4;
    /** The first that takes {@link #profile()}. */
    public static final int PROFILES = 2;
    /** The first that reads a want's context and takes {@link #profiles()}. */
    public static final int CONTEXTS = 3;
    /** The first that takes {@link #games()}. */
    public static final int GAMES = 4;
    private static final Pattern NAMESPACE = Pattern.compile("[a-z0-9_.-]+");

    private final String namespace;
    private final ToIntFunction<Capability> priority;
    private final String hello;
    private final String want;
    private final String ack;
    private final String profile;
    private final String profiles;
    private final String games;

    public ProtocolMod(@NotNull String namespace, int priority) { this(namespace, c -> priority); }

    public ProtocolMod(@NotNull String namespace, @NotNull ToIntFunction<Capability> priority) {
        if (!NAMESPACE.matcher(namespace).matches()) throw new IllegalArgumentException("not a channel namespace: " + namespace);
        this.namespace = namespace;
        this.priority = priority;
        this.hello = namespace + ":hello";
        this.want = namespace + ":want";
        this.ack = namespace + ":ack";
        this.profile = namespace + ":profile";
        this.profiles = namespace + ":profiles";
        this.games = namespace + ":games";
    }

    /** Ours: above Animatium's 0 for any capability both offer. */
    public static @NotNull ProtocolMod cuttlefish() { return new ProtocolMod(CUTTLEFISH, 10); }

    /** {@code String} mod version, {@code VarInt} protocol, capability ids, {@code (id, version)} of mods beside it, whether the player refuses a server's rules, then whether a debug build's Test Rules is on. */
    public @NotNull String hello() { return hello; }

    /**
     * {@code VarInt} seq, per capability its id and {@code (String, Double)} parameters, the ids a player may not turn
     * off, then per capability the keys a player picks: {@code (String, Double list)}, the first the default. From
     * {@link #CONTEXTS}, then whether a context follows, and its {@code String} id, name, era and
     * listed profile ({@code ""} for none).
     */
    public @NotNull String want() { return want; }

    /** {@code VarInt} seq, the ids it applied, whether the player refuses, per applied id the numbers it runs, then whether Test Rules is on. Sent again on a pick. */
    public @NotNull String ack() { return ack; }

    /** {@code String} name, then {@code (String id, String value)} settings. */
    public @NotNull String profile() { return profile; }

    /** {@code VarInt} count, then each {@code String} name, era, and {@code (String id, String value)} settings over the era's. */
    public @NotNull String profiles() { return profiles; }

    /** {@code VarInt} count, then each game's {@code String} id, name, era and listed profile ({@code ""} for none). */
    public @NotNull String games() { return games; }

    @Override public @NotNull String id() { return namespace; }

    @Override public int priority(@NotNull Capability capability) { return priority.applyAsInt(capability); }

    @Override public @NotNull Set<String> channels() { return Set.of(hello, ack); }

    @Override
    public @Nullable ModSession handshake(@NotNull Player player, @NotNull String channel, byte @NotNull [] data) {
        if (!hello.equals(channel)) return null;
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
            boolean refuses = flag(buf);
            return new Session(this, version, protocol, Set.copyOf(offers), Map.copyOf(beside), refuses, flag(buf));
        } catch (RuntimeException malformed) {
            return null;
        }
    }

    // left out by a mod from before it
    private static boolean flag(NetworkBuffer buf) { return buf.readableBytes() > 0 && buf.read(NetworkBuffer.BOOLEAN); }

    public static final class Session implements ModSession {
        private final ProtocolMod mod;
        private final String version;
        private final int protocol;
        private final Set<Capability> offers;
        private final Map<String, String> beside;
        private int seq;
        private volatile Set<Capability> wanted = Set.of();
        private volatile Set<Capability> acked = Set.of();
        private volatile boolean refuses, testing;
        private volatile Map<Capability, Map<String, Double>> running = Map.of();
        private List<ModProfile> listed = List.of();
        private List<ModContext> known = List.of();

        Session(ProtocolMod mod, String version, int protocol, Set<Capability> offers, Map<String, String> beside, boolean refuses, boolean testing) {
            this.mod = mod;
            this.version = version;
            this.protocol = protocol;
            this.offers = offers;
            this.beside = beside;
            this.refuses = refuses;
            this.testing = testing;
        }

        @Override public @NotNull ClientMod mod() { return mod; }
        @Override public @NotNull String version() { return version; }
        @Override public @NotNull Set<Capability> offers() { return offers; }
        @Override public boolean advertised() { return true; }
        @Override public boolean refuses() { return refuses; }
        @Override public boolean testing() { return testing; }

        public int protocol() { return protocol; }

        /** Other mods the client runs, by id, with their versions. */
        public @NotNull Map<String, String> beside() { return beside; }

        @Override
        public void send(@NotNull Player player, @NotNull Map<Capability, Map<String, Double>> on, @NotNull Set<Capability> required) {
            send(player, on, required, Map.of(), null);
        }

        @Override
        public void send(@NotNull Player player, @NotNull Map<Capability, Map<String, Double>> on, @NotNull Set<Capability> required,
                         @NotNull Map<Capability, Map<String, List<Double>>> choices) {
            send(player, on, required, choices, null);
        }

        @Override
        public synchronized void send(@NotNull Player player, @NotNull Map<Capability, Map<String, Double>> on, @NotNull Set<Capability> required,
                                      @NotNull Map<Capability, Map<String, List<Double>>> choices, @Nullable ModContext context) {
            wanted = Set.copyOf(on.keySet());
            // a dropped capability stops counting at once; an added one waits for the ack
            Set<Capability> kept = new HashSet<>(acked);
            kept.retainAll(on.keySet());
            acked = Set.copyOf(kept);
            NetworkBuffer buf = NetworkBuffer.resizableBuffer(64, MinecraftServer.process());
            buf.write(NetworkBuffer.VAR_INT, ++seq);
            buf.write(NetworkBuffer.VAR_INT, on.size());
            on.forEach((c, values) -> {
                buf.write(NetworkBuffer.STRING, c.id());
                buf.write(NetworkBuffer.VAR_INT, values.size());
                values.forEach((key, value) -> {
                    buf.write(NetworkBuffer.STRING, key);
                    buf.write(NetworkBuffer.DOUBLE, value);
                });
            });
            buf.write(NetworkBuffer.STRING.list(), required.stream().map(Capability::id).sorted().toList());
            buf.write(NetworkBuffer.VAR_INT, choices.size());
            choices.forEach((c, keys) -> {
                buf.write(NetworkBuffer.STRING, c.id());
                buf.write(NetworkBuffer.VAR_INT, keys.size());
                keys.forEach((key, values) -> {
                    buf.write(NetworkBuffer.STRING, key);
                    buf.write(NetworkBuffer.DOUBLE.list(), values);
                });
            });
            if (protocol >= CONTEXTS) {
                buf.write(NetworkBuffer.BOOLEAN, context != null);
                if (context != null) {
                    buf.write(NetworkBuffer.STRING, context.id());
                    buf.write(NetworkBuffer.STRING, context.name());
                    buf.write(NetworkBuffer.STRING, context.era().wire());
                    buf.write(NetworkBuffer.STRING, context.profile() == null ? "" : context.profile());
                }
            }
            byte[] out = new byte[(int) buf.writeIndex()];
            buf.copyTo(0, out, 0, out.length);
            player.sendPluginMessage(mod.want, out);
        }

        @Override
        public boolean offerProfile(@NotNull Player player, @NotNull String name, @NotNull Map<String, String> settings) {
            if (protocol < PROFILES) return false;
            NetworkBuffer buf = NetworkBuffer.resizableBuffer(64, MinecraftServer.process());
            buf.write(NetworkBuffer.STRING, name);
            buf.write(NetworkBuffer.VAR_INT, settings.size());
            settings.forEach((id, value) -> {
                buf.write(NetworkBuffer.STRING, id);
                buf.write(NetworkBuffer.STRING, value);
            });
            byte[] out = new byte[(int) buf.writeIndex()];
            buf.copyTo(0, out, 0, out.length);
            player.sendPluginMessage(mod.profile, out);
            return true;
        }

        @Override
        public synchronized boolean listProfiles(@NotNull Player player, @NotNull List<ModProfile> profiles) {
            if (protocol < CONTEXTS) return false;
            if (profiles.equals(listed)) return true;
            listed = List.copyOf(profiles);
            NetworkBuffer buf = NetworkBuffer.resizableBuffer(64, MinecraftServer.process());
            buf.write(NetworkBuffer.VAR_INT, profiles.size());
            for (ModProfile p : profiles) {
                buf.write(NetworkBuffer.STRING, p.name());
                buf.write(NetworkBuffer.STRING, p.era().wire());
                buf.write(NetworkBuffer.VAR_INT, p.settings().size());
                p.settings().forEach((id, value) -> {
                    buf.write(NetworkBuffer.STRING, id);
                    buf.write(NetworkBuffer.STRING, value);
                });
            }
            byte[] out = new byte[(int) buf.writeIndex()];
            buf.copyTo(0, out, 0, out.length);
            player.sendPluginMessage(mod.profiles, out);
            return true;
        }

        @Override
        public synchronized boolean listGames(@NotNull Player player, @NotNull List<ModContext> games) {
            if (protocol < GAMES) return false;
            if (games.equals(known)) return true;
            known = List.copyOf(games);
            NetworkBuffer buf = NetworkBuffer.resizableBuffer(64, MinecraftServer.process());
            buf.write(NetworkBuffer.VAR_INT, games.size());
            for (ModContext game : games) {
                buf.write(NetworkBuffer.STRING, game.id());
                buf.write(NetworkBuffer.STRING, game.name());
                buf.write(NetworkBuffer.STRING, game.era().wire());
                buf.write(NetworkBuffer.STRING, game.profile() == null ? "" : game.profile());
                buf.write(NetworkBuffer.STRING, game.family() == null ? "" : game.family().id());
                buf.write(NetworkBuffer.STRING, game.family() == null ? "" : game.family().name());
            }
            // after the list, so a mod that stops at its end still reads it
            for (ModContext game : games) buf.write(NetworkBuffer.VAR_INT, game.color());
            byte[] out = new byte[(int) buf.writeIndex()];
            buf.copyTo(0, out, 0, out.length);
            player.sendPluginMessage(mod.games, out);
            return true;
        }

        /** {@code <namespace>:<capability id>}. */
        @Override
        public @Nullable String channel(@NotNull Capability capability) {
            return capability.kind() == Capability.Kind.WIRE ? mod.namespace + ":" + capability.id() : null;
        }

        @Override
        public @Nullable Map<String, Double> running(@NotNull Capability capability) { return running.get(capability); }

        @Override
        public boolean applied(@NotNull Capability capability) {
            return capability.kind() == Capability.Kind.TRAIT ? offers.contains(capability) : acked.contains(capability);
        }

        @Override
        public synchronized boolean receive(@NotNull String channel, byte @NotNull [] data) {
            if (!mod.ack.equals(channel)) return false;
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
                refuses = flag(buf);
                Map<Capability, Map<String, Double>> numbers = new HashMap<>();
                if (buf.readableBytes() > 0) {
                    for (int n = buf.read(NetworkBuffer.VAR_INT); n > 0; n--) {
                        Capability c = Capability.byId(buf.read(NetworkBuffer.STRING));
                        Map<String, Double> values = new HashMap<>();
                        for (int k = buf.read(NetworkBuffer.VAR_INT); k > 0; k--) values.put(buf.read(NetworkBuffer.STRING), buf.read(NetworkBuffer.DOUBLE));
                        if (c != null && applied.contains(c)) numbers.put(c, Map.copyOf(values));
                    }
                }
                running = Map.copyOf(numbers);
                testing = flag(buf);
                return true;
            } catch (RuntimeException malformed) {
                return false;
            }
        }
    }
}
