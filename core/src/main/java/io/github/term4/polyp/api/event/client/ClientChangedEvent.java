package io.github.term4.polyp.api.event.client;

import io.github.term4.polyp.tracking.Client;
import net.minestom.server.entity.Player;
import net.minestom.server.event.trait.PlayerEvent;
import org.jetbrains.annotations.NotNull;

/** What Polyp knows of {@code player}'s client changed: its version arrived, a mod said hello or confirmed. Polyp's own views have re-drawn by now. */
public record ClientChangedEvent(@NotNull Player player, @NotNull Client before, @NotNull Client after) implements PlayerEvent {

    @Override
    public @NotNull Player getPlayer() { return player; }
}
