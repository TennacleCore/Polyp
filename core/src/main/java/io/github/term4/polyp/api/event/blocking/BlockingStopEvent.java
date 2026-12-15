package io.github.term4.polyp.api.event.blocking;

import org.jetbrains.annotations.NotNull;
import net.minestom.server.entity.Entity;
import net.minestom.server.event.trait.EntityEvent;
import io.github.term4.polyp.world.WorldEvent;
import io.github.term4.polyp.world.MechanicsWorld;
import net.minestom.server.entity.Player;
import net.minestom.server.entity.PlayerHand;
import net.minestom.server.item.ItemStack;

/** Fired when a player lowers a blocked item - released, finished, or interrupted (held-slot switch). */
public record BlockingStopEvent(Player player, PlayerHand hand, ItemStack item) implements WorldEvent, EntityEvent {
    /** The player's gameplay world. */
    public MechanicsWorld world() { return MechanicsWorld.find(player()); }

    @Override public @NotNull Entity getEntity() { return player(); }
}
