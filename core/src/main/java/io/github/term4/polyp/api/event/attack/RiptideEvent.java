package io.github.term4.polyp.api.event.attack;

import io.github.term4.polyp.world.MechanicsWorld;
import io.github.term4.polyp.world.WorldEvent;
import net.minestom.server.entity.Player;
import net.minestom.server.event.trait.CancellableEvent;
import net.minestom.server.event.trait.PlayerInstanceEvent;
import net.minestom.server.item.ItemStack;
import org.jetbrains.annotations.NotNull;

/**
 * A riptide release is about to spin. Cancel for no spin, sound or wear; the client still launches itself, which only
 * a refused draw ({@code RiptideConfig.canDraw}) prevents.
 */
public final class RiptideEvent implements WorldEvent, PlayerInstanceEvent, CancellableEvent {

    private final Player player;
    private final ItemStack trident;
    private final int level;
    private int spinTicks;
    private float spinDamage;
    private boolean cancelled;

    public RiptideEvent(Player player, ItemStack trident, int level, int spinTicks, float spinDamage) {
        this.player = player;
        this.trident = trident;
        this.level = level;
        this.spinTicks = spinTicks;
        this.spinDamage = spinDamage;
    }

    public ItemStack trident() { return trident; }
    public int level() { return level; }
    public int spinTicks() { return spinTicks; }
    public void spinTicks(int spinTicks) { this.spinTicks = spinTicks; }
    public float spinDamage() { return spinDamage; }
    public void spinDamage(float spinDamage) { this.spinDamage = spinDamage; }

    @Override public @NotNull Player getPlayer() { return player; }
    @Override public boolean isCancelled() { return cancelled; }
    @Override public void setCancelled(boolean cancel) { this.cancelled = cancel; }
    @Override public MechanicsWorld world() { return MechanicsWorld.find(player); }
}
