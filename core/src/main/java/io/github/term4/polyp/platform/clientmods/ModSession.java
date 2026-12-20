package io.github.term4.polyp.platform.clientmods;

import net.minestom.server.entity.Player;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.Map;
import java.util.Set;

/** One player's handshake with one {@link ClientMod}. */
public interface ModSession {

    @NotNull ClientMod mod();

    @NotNull String version();

    @NotNull Set<Capability> offers();

    /** Whether {@link #offers} is the client's own list rather than assumed from its version; a WIRE capability needs it. */
    boolean advertised();

    /** The whole set this mod should apply, each with its numbers by key; anything left out it must not. {@code required}: the part a player may not turn off midway. */
    void send(@NotNull Player player, @NotNull Map<Capability, Map<String, Double>> on, @NotNull Set<Capability> required);

    /** Whether the player turned the server's rules off in the mod: it keeps a required one on until the server drops it. */
    default boolean refuses() { return false; }

    /** Whether the client applies {@code capability} yet; a mod that confirms what it applied answers from that. */
    default boolean applied(@NotNull Capability capability) { return true; }

    /** The channel a {@link Capability.Kind#WIRE WIRE} capability's data goes out on; null when this mod takes none. */
    default @Nullable String channel(@NotNull Capability capability) { return null; }

    /** A later message on one of the mod's channels; true when it changed what {@link #applied} answers. */
    default boolean receive(@NotNull String channel, byte @NotNull [] data) { return false; }
}
