package io.github.term4.polyp.tracking;

import io.github.term4.polyp.platform.clientmods.Capability;
import io.github.term4.polyp.platform.clientmods.ClientModState;
import io.github.term4.polyp.platform.clientmods.ModSession;
import io.github.term4.polyp.platform.player.PolypPlayer;
import net.minestom.server.entity.Player;
import org.jetbrains.annotations.NotNull;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * What a client is known to be at one moment. {@code protocol} is {@link ClientVersion#UNKNOWN_PROTOCOL} until it
 * arrives, {@code assumed} answers meanwhile; {@code mods} as "id version"; {@code deferred} what its mods do in Polyp's place.
 */
public record Client(int protocol, int assumed, @NotNull List<String> mods, @NotNull Set<Capability> deferred) {

    static @NotNull Client of(@NotNull Player player, @NotNull ClientInfoTracker info) {
        List<String> mods = new ArrayList<>();
        Set<Capability> deferred = new HashSet<>();
        if (player instanceof PolypPlayer op) {
            ClientModState state = op.compat().mods();
            for (ModSession session : state.sessions()) mods.add(session.mod().id() + " " + session.version());
            if (state.any()) for (Capability capability : Capability.all()) if (state.defers(capability)) deferred.add(capability);
        }
        return new Client(info.getProtocol(player), info.protocolOrAssumed(player), List.copyOf(mods), Set.copyOf(deferred));
    }
}
