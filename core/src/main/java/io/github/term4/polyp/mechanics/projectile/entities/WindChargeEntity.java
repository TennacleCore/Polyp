package io.github.term4.polyp.mechanics.projectile.entities;

import io.github.term4.polyp.config.FieldValue;
import io.github.term4.polyp.Services;
import io.github.term4.polyp.entity.EndCrystalEntity;
import io.github.term4.polyp.mechanics.explosion.Blast;
import io.github.term4.polyp.mechanics.explosion.ExplosionSystem;
import io.github.term4.polyp.mechanics.projectile.ProjectileSnapshot;
import io.github.term4.polyp.mechanics.projectile.types.ProjectileTypeConfig;
import io.github.term4.polyp.world.MechanicsWorld;
import net.minestom.server.coordinate.Point;
import net.minestom.server.coordinate.Vec;
import net.minestom.server.entity.Entity;
import net.minestom.server.entity.EntityType;
import net.minestom.server.instance.block.BlockFace;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/** {@code WindCharge}: a straight, undragged shot that bursts into a damage-free 1.2 blast on any contact. */
public class WindChargeEntity extends ManagedProjectile {

    public static final float POWER = 1.2F;

    private float power() {
        return FieldValue.resolve(typeConfig().explosionPower, context(), (double) POWER).floatValue();
    }

    public WindChargeEntity(@Nullable Entity shooter, @NotNull EntityType entityType,
                            ProjectileSnapshot snap, ProjectileTypeConfig effectiveConfig) {
        super(shooter, entityType, snap, effectiveConfig);
    }

    @Override
    protected boolean canHit(@NotNull Entity entity) {
        return !(entity instanceof WindChargeEntity) && !(entity instanceof EndCrystalEntity) && super.canHit(entity);
    }

    @Override
    protected void onImpact(@Nullable Entity hitEntity) {
        super.onImpact(hitEntity);
        Services s = services();
        ExplosionSystem explosion = s != null ? s.explosion() : null;
        if (explosion == null || getInstance() == null) return;
        explosion.explode(MechanicsWorld.of(this), burstAt(hitEntity), power(), this, hitEntity,
                FieldValue.resolve(typeConfig().blast, context(), Blast.WIND_CHARGE));
    }

    // onHitBlock bursts a quarter block off the face it struck
    private Point burstAt(@Nullable Entity hitEntity) {
        BlockFace face = impactFace();
        if (hitEntity != null || face == null) return getPosition();
        Vec normal = face.toDirection().vec();
        return getPosition().add(normal.mul(0.25));
    }

    // AbstractHurtingProjectile: gone at once in an unloaded chunk
    @Override
    protected int unloadedLimit() {
        return 0;
    }
}
