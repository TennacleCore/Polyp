package io.github.term4.polyp.mechanics.projectile.entities;

import io.github.term4.polyp.Services;
import io.github.term4.polyp.config.FieldValue;
import io.github.term4.polyp.fx.Fx;
import io.github.term4.polyp.fx.FxContext;
import io.github.term4.polyp.mechanics.damage.DamageSnapshot;
import io.github.term4.polyp.mechanics.damage.types.explosion.FireworksDamage;
import io.github.term4.polyp.mechanics.knockback.KnockbackSnapshot;
import io.github.term4.polyp.mechanics.mobs.path.Sight;
import io.github.term4.polyp.mechanics.projectile.ProjectileConfigResolver.ProjectileContext;
import io.github.term4.polyp.mechanics.projectile.ProjectileConfigResolver.ResolvedHit;
import io.github.term4.polyp.mechanics.projectile.ProjectileSnapshot;
import io.github.term4.polyp.mechanics.projectile.types.ProjectileTypeConfig;
import io.github.term4.polyp.world.MechanicsWorld;
import net.minestom.server.coordinate.Pos;
import net.minestom.server.entity.Entity;
import net.minestom.server.entity.EntityType;
import net.minestom.server.entity.LivingEntity;
import net.minestom.server.entity.metadata.projectile.FireworkRocketMeta;
import net.minestom.server.item.ItemStack;
import net.minestom.server.item.Material;
import net.minestom.server.network.packet.server.play.EntityStatusPacket;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/** {@code FireworkRocketEntity} shot at an angle: flies straight, bursts at the end of its fuse or on a hit. */
public class FireworkEntity extends ManagedProjectile {

    private static final byte BURST = 17;

    private final ProjectileTypeConfig.@Nullable Rocket rocket;
    private ItemStack item = ItemStack.of(Material.FIREWORK_ROCKET);
    private int life;
    private int fuse;
    private boolean burst;

    public FireworkEntity(@Nullable Entity shooter, @NotNull EntityType entityType,
                          ProjectileSnapshot snap, ProjectileTypeConfig effectiveConfig) {
        super(shooter, entityType, snap, effectiveConfig);
        this.rocket = FieldValue.resolve(effectiveConfig.rocket, ProjectileContext.of(snap, services()));
        setRocket(item);
        if (getEntityMeta() instanceof FireworkRocketMeta meta) meta.setShotAtAngle(true);
    }

    public void setRocket(ItemStack stack) {
        this.item = stack.withAmount(1);
        this.fuse = rocket != null ? rocket.fuse().applyAsInt(item) : 0;
        if (getEntityMeta() instanceof FireworkRocketMeta meta) meta.setFireworkInfo(item);
    }

    public int fuse() { return fuse; }

    @Override
    protected void updateProjectile(long time) {
        super.updateProjectile(time);
        if (life == 0) Fx.play(services(), Fx.FIREWORK_LAUNCH, FxContext.of(this));
        if (++life > fuse) burst();
    }

    @Override
    protected void onImpact(@Nullable Entity hitEntity) { burst(); }

    private void burst() {
        if (burst || isRemoved()) return;
        burst = true;
        sendPacketToViewers(new EntityStatusPacket(getEntityId(), BURST));
        if (rocket != null) blast(rocket);
        remove();
    }

    private void blast(ProjectileTypeConfig.Rocket r) {
        double damage = r.damage().applyAsDouble(item);
        Services s = services();
        if (damage <= 0 || s == null || s.damage() == null) return;
        Pos center = getPosition();
        for (Entity e : MechanicsWorld.of(this).nearbyEntities(center, r.radius() + 2)) {
            if (!(e instanceof LivingEntity target) || target.isDead()) continue;
            double d = center.distance(target.getPosition());
            if (d > r.radius() || r.lineOfSight() && !seen(center, target)) continue;
            float amount = (float) (damage * r.falloff().applyAsDouble((r.radius() - d) / r.radius()));
            DamageSnapshot snap = DamageSnapshot.of(target, FireworksDamage.INSTANCE)
                    .withSource(shooter).withPoint(center).withDetail(this).withAmount(amount);
            ResolvedHit hit = resolveHit(target);
            s.damage().land(snap, () -> {
                var outcome = s.damage().apply(snap);
                if (outcome.landed() && hit.knockback() != null && s.knockback() != null) {
                    s.knockback().apply(new KnockbackSnapshot(target, false, null, center, null, hit.knockback()));
                }
                return outcome;
            });
        }
    }

    // the feet, then mid-body
    private boolean seen(Pos center, LivingEntity target) {
        MechanicsWorld world = MechanicsWorld.of(this);
        Pos feet = target.getPosition();
        return Sight.clear(world, center, feet)
                || Sight.clear(world, center, feet.add(0, target.getBoundingBox().height() * 0.5, 0));
    }
}
