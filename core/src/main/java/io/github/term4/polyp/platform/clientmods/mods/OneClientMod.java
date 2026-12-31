package io.github.term4.polyp.platform.clientmods.mods;

import io.github.term4.polyp.platform.clientmods.Capability;
import io.github.term4.polyp.platform.clientmods.ClientMod;
import io.github.term4.polyp.platform.clientmods.ModSession;
import net.minestom.server.entity.Player;
import net.minestom.server.network.NetworkBuffer;
import net.minestom.server.tag.Tag;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static io.github.term4.polyp.platform.clientmods.Capability.LEFT_CLICK_ITEM_USE;
import static io.github.term4.polyp.platform.clientmods.Capability.MINING_ITEM_USE;
import static io.github.term4.polyp.platform.clientmods.Capability.MISS_PENALTY;

/**
 * OneClient, by the server protocol of its PolyPlus mod (Polyfrost/Server-API, protocol 2). It lists the options it
 * takes, keeps the player's own values and puts them back when they leave.
 */
public final class OneClientMod implements ClientMod {

    public static final String CHANNEL = "oneclient:api";

    private static final int PROTOCOL = 2, MAX_KEYS = 4096;
    private static final int HELLO = 0, CAPABILITIES = 1;
    private static final int WELCOME = 0, SET_OPTIONS = 1;
    private static final byte RESET = 0, BOOLEAN = 1;
    private static final Tag<String> VERSION = Tag.Transient("polyp:oneclient-version");

    // one switch for use while mining and mining while using: neither can be had alone
    private static final String DIG_AND_USE = "combat.allow-dig-and-use";
    private static final Map<String, Set<Capability>> KEYS = new LinkedHashMap<>();

    static {
        KEYS.put("combat.disable-miss-penalty", Set.of(MISS_PENALTY));
        KEYS.put("combat.disable-block-miss-penalty", Set.of(MISS_PENALTY));
        KEYS.put(DIG_AND_USE, Set.of(LEFT_CLICK_ITEM_USE, MINING_ITEM_USE));
    }

    @Override public @NotNull String id() { return "oneclient"; }

    /** Below every mod made for these. */
    @Override public int priority(@NotNull Capability capability) { return -1; }

    @Override public @NotNull Set<String> channels() { return Set.of(CHANNEL); }

    @Override
    public @Nullable ModSession handshake(@NotNull Player player, @NotNull String channel, byte @NotNull [] data) {
        try {
            NetworkBuffer in = NetworkBuffer.wrap(data, 0, data.length);
            switch (in.read(NetworkBuffer.VAR_INT)) {
                case HELLO -> {
                    in.read(NetworkBuffer.VAR_INT);
                    player.setTag(VERSION, in.read(NetworkBuffer.STRING));
                    player.sendPluginMessage(CHANNEL, NetworkBuffer.makeArray(out -> {
                        out.write(NetworkBuffer.VAR_INT, WELCOME);
                        out.write(NetworkBuffer.VAR_INT, PROTOCOL);
                        out.write(NetworkBuffer.STRING, "polyp");
                    }));
                    return null;
                }
                case CAPABILITIES -> {
                    int count = in.read(NetworkBuffer.VAR_INT);
                    if (count < 0 || count > MAX_KEYS) return null;
                    Set<String> keys = new HashSet<>();
                    for (int i = 0; i < count; i++) keys.add(in.read(NetworkBuffer.STRING));
                    String version = player.getTag(VERSION);
                    return new Session(this, version == null ? "unknown" : version, keys);
                }
                default -> { return null; }
            }
        } catch (RuntimeException malformed) {
            return null;
        }
    }

    private static final class Session implements ModSession {
        private final OneClientMod mod;
        private final String version;
        private final List<String> keys;
        private final Set<Capability> offers = new LinkedHashSet<>();
        private volatile Set<Capability> applied = Set.of();

        Session(OneClientMod mod, String version, Set<String> listed) {
            this.mod = mod;
            this.version = version;
            this.keys = KEYS.keySet().stream().filter(listed::contains).toList();
            for (Set<Capability> each : KEYS.values()) offers.addAll(each);
            KEYS.forEach((key, each) -> { if (!listed.contains(key)) offers.removeAll(each); });
        }

        @Override public @NotNull ClientMod mod() { return mod; }

        @Override public @NotNull String version() { return version; }

        @Override public @NotNull Set<Capability> offers() { return Set.copyOf(offers); }

        @Override public boolean advertised() { return true; }

        @Override public boolean applied(@NotNull Capability capability) { return applied.contains(capability); }

        @Override
        public void send(@NotNull Player player, @NotNull Map<Capability, Map<String, Double>> on, @NotNull Set<Capability> required) {
            Set<Capability> now = new HashSet<>();
            for (String key : keys) if (on.keySet().containsAll(KEYS.get(key))) now.addAll(KEYS.get(key));
            applied = Set.copyOf(now);
            player.sendPluginMessage(CHANNEL, NetworkBuffer.makeArray(out -> {
                out.write(NetworkBuffer.VAR_INT, SET_OPTIONS);
                out.write(NetworkBuffer.VAR_INT, keys.size());
                for (String key : keys) {
                    out.write(NetworkBuffer.STRING, key);
                    if (now.containsAll(KEYS.get(key))) {
                        out.write(NetworkBuffer.BYTE, BOOLEAN);
                        out.write(NetworkBuffer.BOOLEAN, true);
                    } else {
                        out.write(NetworkBuffer.BYTE, RESET);
                    }
                }
            }));
        }
    }
}
