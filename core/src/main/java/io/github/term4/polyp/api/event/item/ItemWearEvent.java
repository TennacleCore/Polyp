package io.github.term4.polyp.api.event.item;

import io.github.term4.polyp.world.MechanicsWorld;
import io.github.term4.polyp.world.WorldEvent;
import net.minestom.server.entity.EquipmentSlot;
import net.minestom.server.entity.LivingEntity;
import net.minestom.server.event.trait.CancellableEvent;
import net.minestom.server.event.trait.EntityInstanceEvent;
import net.minestom.server.item.ItemStack;
import org.jetbrains.annotations.NotNull;

/** {@code item} in {@code slot} is about to take {@link #amount()} wear, before Unbreaking; negative repairs. */
public final class ItemWearEvent implements WorldEvent, EntityInstanceEvent, CancellableEvent {

    private final LivingEntity holder;
    private final EquipmentSlot slot;
    private final ItemStack item;
    private int amount;
    private boolean cancelled;

    public ItemWearEvent(@NotNull LivingEntity holder, @NotNull EquipmentSlot slot, @NotNull ItemStack item, int amount) {
        this.holder = holder;
        this.slot = slot;
        this.item = item;
        this.amount = amount;
    }

    public @NotNull EquipmentSlot slot() { return slot; }
    public @NotNull ItemStack item() { return item; }
    public int amount() { return amount; }
    public void amount(int amount) { this.amount = amount; }

    @Override public @NotNull LivingEntity getEntity() { return holder; }
    @Override public boolean isCancelled() { return cancelled; }
    @Override public void setCancelled(boolean cancel) { this.cancelled = cancel; }
    @Override public MechanicsWorld world() { return MechanicsWorld.find(holder); }
}
