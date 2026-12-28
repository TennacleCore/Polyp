package io.github.term4.polyp.api.event.attack;

import io.github.term4.polyp.world.MechanicsWorld;
import io.github.term4.polyp.world.WorldEvent;
import net.minestom.server.entity.Entity;
import net.minestom.server.entity.LivingEntity;
import net.minestom.server.event.trait.CancellableEvent;
import net.minestom.server.event.trait.EntityInstanceEvent;
import net.minestom.server.item.ItemStack;
import org.jetbrains.annotations.NotNull;

/** A falling hit with a smashing weapon, before its damage; cancel and it lands as a plain hit. */
public final class MaceSmashEvent implements WorldEvent, EntityInstanceEvent, CancellableEvent {

    private final LivingEntity attacker;
    private final Entity victim;
    private final ItemStack weapon;
    private final double fall;
    private float bonus;
    private boolean shove = true;
    private boolean windBurst = true;
    private boolean cancelled;

    public MaceSmashEvent(LivingEntity attacker, Entity victim, ItemStack weapon, double fall, float bonus) {
        this.attacker = attacker;
        this.victim = victim;
        this.weapon = weapon;
        this.fall = fall;
        this.bonus = bonus;
    }

    public Entity victim() { return victim; }
    public ItemStack weapon() { return weapon; }
    public double fall() { return fall; }
    /** Added after the charge, before the crit. */
    public float bonus() { return bonus; }
    public void bonus(float bonus) { this.bonus = bonus; }
    /** Whether bodies near the victim are pushed away. */
    public boolean shove() { return shove; }
    public void shove(boolean shove) { this.shove = shove; }
    public boolean windBurst() { return windBurst; }
    public void windBurst(boolean windBurst) { this.windBurst = windBurst; }

    @Override public @NotNull LivingEntity getEntity() { return attacker; }
    @Override public boolean isCancelled() { return cancelled; }
    @Override public void setCancelled(boolean cancel) { this.cancelled = cancel; }
    @Override public MechanicsWorld world() { return MechanicsWorld.find(attacker); }
}
