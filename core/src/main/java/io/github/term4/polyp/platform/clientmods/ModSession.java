package io.github.term4.polyp.platform.clientmods;

import net.minestom.server.entity.Player;
import org.jetbrains.annotations.NotNull;

import java.util.Set;

/** One player's handshake with one {@link ClientMod}. */
public interface ModSession {

    @NotNull ClientMod mod();

    @NotNull String version();

    @NotNull Set<Capability> offers();

    /** Whether {@link #offers} is the client's own list rather than assumed from its version; a WIRE capability needs it. */
    boolean advertised();

    /** The whole set this mod should apply; anything left out it must not. */
    void send(@NotNull Player player, @NotNull Set<Capability> on);
}
