package io.github.term4.polyp.api.event.item;

import io.github.term4.polyp.world.MechanicsWorld;
import io.github.term4.polyp.world.WorldEvent;
import net.minestom.server.entity.EquipmentSlot;
import net.minestom.server.entity.LivingEntity;
import net.minestom.server.event.trait.EntityInstanceEvent;
import net.minestom.server.item.ItemStack;
import org.jetbrains.annotations.NotNull;

/** {@code item} wore out of {@code slot}; the slot already holds what is left. */
public record ItemBreakEvent(@NotNull LivingEntity holder, @NotNull EquipmentSlot slot, @NotNull ItemStack item)
        implements WorldEvent, EntityInstanceEvent {

    @Override public @NotNull LivingEntity getEntity() { return holder; }
    @Override public MechanicsWorld world() { return MechanicsWorld.find(holder); }
}
