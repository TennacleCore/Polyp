package io.github.term4.polyp.platform.clientmods;

import net.minestom.server.entity.Player;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.List;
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

    /** {@code choices}: per capability in {@code on}, values of a key the player may pick among, the first the default. */
    default void send(@NotNull Player player, @NotNull Map<Capability, Map<String, Double>> on, @NotNull Set<Capability> required,
                      @NotNull Map<Capability, Map<String, List<Double>>> choices) {
        send(player, on, required);
    }

    /** {@code context}: what the app says the player is in, or null. */
    default void send(@NotNull Player player, @NotNull Map<Capability, Map<String, Double>> on, @NotNull Set<Capability> required,
                      @NotNull Map<Capability, Map<String, List<Double>>> choices, @Nullable ModContext context) {
        send(player, on, required, choices);
    }

    /** The app's profiles; a mod sends them again only when they change. False when this mod can't take them. */
    default boolean listProfiles(@NotNull Player player, @NotNull List<ModProfile> profiles) { return false; }

    /** The app's games; a mod sends them again only when they change. False when this mod can't take them. */
    default boolean listGames(@NotNull Player player, @NotNull List<ModContext> games) { return false; }

    /** The numbers the client last said it runs {@code capability} with, its picks included; null when it does not say. */
    default @Nullable Map<String, Double> running(@NotNull Capability capability) { return null; }

    /** Offers the mod's own settings, by its ids, for the player to take for the visit, keep, or decline. False when this mod can't. */
    default boolean offerProfile(@NotNull Player player, @NotNull String name, @NotNull Map<String, String> settings) { return false; }

    /** Whether the player turned the server's rules off in the mod: it keeps a required one on until the server drops it. */
    default boolean refuses() { return false; }

    /** Whether a debug build of the mod lets the player set any rule, whatever the server wants. */
    default boolean testing() { return false; }

    /** Whether the client applies {@code capability} yet; a mod that confirms what it applied answers from that. */
    default boolean applied(@NotNull Capability capability) { return true; }

    /** The channel a {@link Capability.Kind#WIRE WIRE} capability's data goes out on; null when this mod takes none. */
    default @Nullable String channel(@NotNull Capability capability) { return null; }

    /** A later message on one of the mod's channels; true when it changed what {@link #applied} answers. */
    default boolean receive(@NotNull String channel, byte @NotNull [] data) { return false; }
}
