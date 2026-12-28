package io.github.term4.polyp.api.event.item;

import io.github.term4.polyp.world.MechanicsWorld;
import io.github.term4.polyp.world.WorldEvent;
import net.minestom.server.entity.Player;
import net.minestom.server.event.trait.CancellableEvent;
import net.minestom.server.event.trait.PlayerInstanceEvent;
import net.minestom.server.item.Material;
import org.jetbrains.annotations.NotNull;

/** {@code material} is about to go on cooldown for {@link #ticks()} vanilla ticks; cancel or set 0 for none. */
public final class ItemCooldownEvent implements WorldEvent, PlayerInstanceEvent, CancellableEvent {

    private final Player player;
    private final Material material;
    private int ticks;
    private boolean cancelled;

    public ItemCooldownEvent(Player player, Material material, int ticks) {
        this.player = player;
        this.material = material;
        this.ticks = ticks;
    }

    public Material material() { return material; }
    public int ticks() { return ticks; }
    public void ticks(int ticks) { this.ticks = ticks; }

    @Override public @NotNull Player getPlayer() { return player; }
    @Override public boolean isCancelled() { return cancelled; }
    @Override public void setCancelled(boolean cancel) { this.cancelled = cancel; }
    @Override public MechanicsWorld world() { return MechanicsWorld.find(player); }
}
