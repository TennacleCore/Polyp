package io.github.term4.polyp.api.event.item;

import io.github.term4.polyp.world.MechanicsWorld;
import io.github.term4.polyp.world.WorldEvent;
import net.minestom.server.entity.ItemEntity;
import net.minestom.server.entity.Player;
import net.minestom.server.event.trait.PlayerInstanceEvent;
import net.minestom.server.item.ItemStack;
import org.jetbrains.annotations.NotNull;

/** {@code stack} reached {@code player}'s inventory; {@link ItemPickupEvent} is the one to refuse or change it. */
public record ItemPickupAppliedEvent(@NotNull Player player, @NotNull ItemEntity item, @NotNull ItemStack stack)
        implements WorldEvent, PlayerInstanceEvent {

    @Override public @NotNull Player getPlayer() { return player; }
    @Override public MechanicsWorld world() { return MechanicsWorld.find(player); }
}
