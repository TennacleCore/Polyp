package io.github.term4.polyp.platform.clientmods;

import net.minestom.server.entity.Player;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.Set;

/** One client mod's adapter: its channels, its handshake, and how it hears a {@link Capability}. */
public interface ClientMod {

    @NotNull String id();

    /** Higher wins {@code capability} when two mods offer it; a profile's {@code modOrder} outranks this. */
    int priority(@NotNull Capability capability);

    /** Client-to-server channels this mod listens on. */
    @NotNull Set<String> channels();

    /** A session from a handshake on {@code channel}; null when the message is not one. */
    @Nullable ModSession handshake(@NotNull Player player, @NotNull String channel, byte @NotNull [] data);
}
