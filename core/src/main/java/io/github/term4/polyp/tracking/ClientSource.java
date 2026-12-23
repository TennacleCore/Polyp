package io.github.term4.polyp.tracking;

import net.minestom.server.entity.Player;
import org.jetbrains.annotations.NotNull;

import java.util.Set;

/** A door client facts come through. Its messages are read inside {@link ClientViews#update}, so it never re-sends anything itself. */
public interface ClientSource {

    @NotNull Set<String> channels();

    /** On the network thread. */
    void receive(@NotNull Player player, @NotNull String channel, byte @NotNull [] data);
}
