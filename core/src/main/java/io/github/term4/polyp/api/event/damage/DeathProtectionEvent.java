package io.github.term4.polyp.api.event.damage;

import io.github.term4.polyp.mechanics.damage.types.DamageType;
import io.github.term4.polyp.world.MechanicsWorld;
import io.github.term4.polyp.world.WorldEvent;
import net.minestom.server.entity.LivingEntity;
import net.minestom.server.entity.PlayerHand;
import net.minestom.server.event.trait.CancellableEvent;
import net.minestom.server.event.trait.EntityInstanceEvent;
import net.minestom.server.item.ItemStack;
import net.minestom.server.item.component.ConsumeEffect;
import org.jetbrains.annotations.NotNull;

import java.util.List;

/**
 * A held {@code death_protection} item (a totem) is about to take a killing blow. Cancel and the blow kills, the
 * other hand untried.
 */
public final class DeathProtectionEvent implements WorldEvent, EntityInstanceEvent, CancellableEvent {

    private final LivingEntity holder;
    private final PlayerHand hand;
    private final ItemStack item;
    private final DamageType type;
    private final List<ConsumeEffect> effects;
    private float health;
    private boolean consume = true;
    private boolean cancelled;

    public DeathProtectionEvent(LivingEntity holder, PlayerHand hand, ItemStack item, DamageType type, float health,
                                List<ConsumeEffect> effects) {
        this.holder = holder;
        this.hand = hand;
        this.item = item;
        this.type = type;
        this.health = health;
        this.effects = effects;
    }

    public PlayerHand hand() { return hand; }
    public ItemStack item() { return item; }
    public DamageType type() { return type; }
    public float health() { return health; }
    public void health(float health) { this.health = health; }
    /** The item's death effects, in order; edit in place. */
    public List<ConsumeEffect> effects() { return effects; }
    public boolean consume() { return consume; }
    public void consume(boolean consume) { this.consume = consume; }

    @Override public @NotNull LivingEntity getEntity() { return holder; }
    @Override public boolean isCancelled() { return cancelled; }
    @Override public void setCancelled(boolean cancel) { this.cancelled = cancel; }
    @Override public MechanicsWorld world() { return MechanicsWorld.find(holder); }
}
