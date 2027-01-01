package io.github.term4.polyp.platform.clientmods.mods;

import io.github.term4.polyp.platform.clientmods.Capability;
import io.github.term4.polyp.platform.clientmods.ClientMod;
import io.github.term4.polyp.platform.clientmods.ModSession;
import net.minestom.server.entity.Player;
import net.minestom.server.network.NetworkBuffer;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.BitSet;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

import static io.github.term4.polyp.platform.clientmods.Capability.*;

/**
 * Official Animatium (Legacy-Visuals-Project/Vidalia; still {@code animatium} on the wire). Its hello lists nothing,
 * so every client is assumed to read all ten feature bits.
 */
public final class AnimatiumMod implements ClientMod {

    /** {@code int} packed version, then an optional dev string. */
    public static final String INFO_CHANNEL = "animatium:info";
    /** Raw {@code BitSet.toByteArray()}, no length prefix; read in configuration and play. */
    public static final String SET_FEATURES_CHANNEL = "animatium:set_server_features";

    // the mod's wire contract; bit 0 (ALL) is never sent, bit 4 (its hooked bobber) is the player's own
    private static final Map<Capability, Integer> BITS = Map.of(
            MISS_PENALTY, 1,
            LEFT_CLICK_ITEM_USE, 2,
            MINING_ITEM_USE, 3,
            PICK_MARGIN, 5,
            LEGACY_SNEAK_HEIGHT, 6,
            CLIENTSIDE_ENTITIES, 7,
            SPRINT_ITEM_USE, 8,
            SPRINT_SNEAK, 9);
    private static final Set<Capability> OFFERS;

    static {
        Set<Capability> offers = new HashSet<>(BITS.keySet());
        offers.add(LEGACY_ANIMATIONS);
        OFFERS = Set.copyOf(offers);
    }

    @Override public @NotNull String id() { return "animatium"; }

    @Override public int priority(@NotNull Capability capability) { return 0; }

    @Override public @NotNull Set<String> channels() { return Set.of(INFO_CHANNEL); }

    /** The bit {@code capability} rides, or -1. */
    public static int bit(@NotNull Capability capability) { return BITS.getOrDefault(capability, -1); }

    @Override
    public @Nullable ModSession handshake(@NotNull Player player, @NotNull String channel, byte @NotNull [] data) {
        return new Session(this, version(data));
    }

    /** {@code major.minor.patch}, packed as {@code major<<8 | minor<<16 | patch}; "unknown" if malformed. */
    static String version(byte[] data) {
        try {
            NetworkBuffer buf = NetworkBuffer.wrap(data, 0, data.length);
            int packed = buf.read(NetworkBuffer.INT);
            String version = ((packed >> 8) & 0xFF) + "." + ((packed >> 16) & 0xFF) + "." + (packed & 0xFF);
            if (buf.read(NetworkBuffer.BOOLEAN)) version += " " + buf.read(NetworkBuffer.STRING);
            return version;
        } catch (RuntimeException malformed) {
            return "unknown";
        }
    }

    private record Session(AnimatiumMod mod, String version) implements ModSession {
        @Override public @NotNull Set<Capability> offers() { return OFFERS; }

        @Override public boolean advertised() { return false; }

        @Override
        public void send(@NotNull Player player, @NotNull Map<Capability, Map<String, Double>> on, @NotNull Set<Capability> required) {
            BitSet bits = new BitSet();
            for (Capability c : on.keySet()) {
                int bit = bit(c);
                if (bit > 0) bits.set(bit);
            }
            player.sendPluginMessage(SET_FEATURES_CHANNEL, bits.toByteArray());
        }
    }
}
