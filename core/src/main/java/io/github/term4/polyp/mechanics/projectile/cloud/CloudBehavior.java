package io.github.term4.polyp.mechanics.projectile.cloud;

import net.minestom.server.entity.LivingEntity;
import net.minestom.server.particle.Particle;
import net.minestom.server.potion.CustomPotionEffect;

import java.util.List;

/** Code on top of a {@link CloudConfig}: each hook defaults to vanilla. */
public interface CloudBehavior {

    CloudBehavior VANILLA = new CloudBehavior() {};

    /** What {@code target} takes this time; {@code base} is the potion's, duration already scaled. */
    default List<CustomPotionEffect> effects(PotionCloud cloud, LivingEntity target, List<CustomPotionEffect> base) {
        return base;
    }

    default boolean affects(PotionCloud cloud, LivingEntity target) { return true; }

    /** The particle the cloud spawns with; {@link PotionCloud#setParticle} changes it later. */
    default Particle particle(PotionCloud cloud, Particle base) { return base; }

    /** After the cloud's own step, before anyone is affected. */
    default void onTick(PotionCloud cloud) {}

    default void onApply(PotionCloud cloud, LivingEntity target) {}
}
