package io.github.term4.polyp.mechanics.explosion;

import net.minestom.server.entity.Entity;
import net.minestom.server.entity.EntityType;
import net.minestom.server.entity.LivingEntity;
import net.minestom.server.entity.Player;
import net.minestom.server.entity.metadata.projectile.AbstractArrowMeta;

/** Heights over a victim's feet a blast pushes from ({@link ExplosionConfig#pushEye}). */
public final class PushEyes {

    private PushEyes() {}

    /** 1.8 {@code getHeadHeight}: 0.08 lower sneaking, no other pose. */
    public static double legacy(Entity entity) {
        return entity instanceof Player player && player.isSneaking() ? 1.62f - 0.08f : standing(entity);
    }

    /** {@link #legacy} with a sneaking player as if standing (Hypixel). */
    public static double standing(Entity entity) {
        if (entity.getEntityType() == EntityType.TNT || entity.getEntityMeta() instanceof AbstractArrowMeta) return 0.0;
        if (entity instanceof LivingEntity) return entity.getEntityType().eyeHeight();
        return (float) entity.getBoundingBox().height() * 0.85f;
    }

    /** 26's {@code ServerExplosion.hurtEntities}: the eye of the current pose, primed TNT's feet. */
    public static double modern(Entity entity) {
        return entity.getEntityType() == EntityType.TNT ? 0.0 : entity.getEyeHeight();
    }
}
