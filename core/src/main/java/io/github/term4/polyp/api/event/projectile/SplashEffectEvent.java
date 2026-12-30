package io.github.term4.polyp.api.event.projectile;

import io.github.term4.polyp.mechanics.projectile.entities.SplashPotionEntity;
import io.github.term4.polyp.world.MechanicsWorld;
import io.github.term4.polyp.world.WorldEvent;
import net.minestom.server.entity.LivingEntity;
import net.minestom.server.event.trait.CancellableEvent;
import net.minestom.server.event.trait.EntityInstanceEvent;
import net.minestom.server.potion.CustomPotionEffect;
import org.jetbrains.annotations.NotNull;

import java.util.List;

/** A splash potion is about to apply {@link #effects()} to {@link #getEntity()}; cancel to spare them. */
public final class SplashEffectEvent implements WorldEvent, EntityInstanceEvent, CancellableEvent {

    private final SplashPotionEntity potion;
    private final LivingEntity target;
    private final List<CustomPotionEffect> effects;
    private double intensity;
    private boolean cancelled;

    public SplashEffectEvent(SplashPotionEntity potion, LivingEntity target, List<CustomPotionEffect> effects, double intensity) {
        this.potion = potion;
        this.target = target;
        this.effects = effects;
        this.intensity = intensity;
    }

    public SplashPotionEntity potion() { return potion; }
    /** Not yet scaled by {@link #intensity()}; edit in place. */
    public List<CustomPotionEffect> effects() { return effects; }
    /** 1 = full strength; scales durations, healing and harm. */
    public double intensity() { return intensity; }
    public void intensity(double intensity) { this.intensity = intensity; }

    @Override public @NotNull LivingEntity getEntity() { return target; }
    @Override public boolean isCancelled() { return cancelled; }
    @Override public void setCancelled(boolean cancel) { this.cancelled = cancel; }
    @Override public MechanicsWorld world() { return MechanicsWorld.of(potion); }
}
