package io.github.term4.polyp.api.event.projectile;

import io.github.term4.polyp.mechanics.projectile.cloud.PotionCloud;
import io.github.term4.polyp.world.MechanicsWorld;
import io.github.term4.polyp.world.WorldEvent;
import net.minestom.server.entity.LivingEntity;
import net.minestom.server.event.trait.CancellableEvent;
import net.minestom.server.event.trait.EntityInstanceEvent;
import net.minestom.server.potion.CustomPotionEffect;
import org.jetbrains.annotations.NotNull;

import java.util.List;

/**
 * A lingering cloud is about to apply {@link #effects()} to {@link #getEntity()}; cancel and it is skipped this time,
 * neither shrinking the cloud nor starting its reapply delay.
 */
public final class CloudEffectEvent implements WorldEvent, EntityInstanceEvent, CancellableEvent {

    private final PotionCloud cloud;
    private final LivingEntity target;
    private final List<CustomPotionEffect> effects;
    private boolean cancelled;

    public CloudEffectEvent(PotionCloud cloud, LivingEntity target, List<CustomPotionEffect> effects) {
        this.cloud = cloud;
        this.target = target;
        this.effects = effects;
    }

    public PotionCloud cloud() { return cloud; }
    /** Durations already scaled; edit in place. */
    public List<CustomPotionEffect> effects() { return effects; }

    @Override public @NotNull LivingEntity getEntity() { return target; }
    @Override public boolean isCancelled() { return cancelled; }
    @Override public void setCancelled(boolean cancel) { this.cancelled = cancel; }
    @Override public MechanicsWorld world() { return MechanicsWorld.of(cloud); }
}
