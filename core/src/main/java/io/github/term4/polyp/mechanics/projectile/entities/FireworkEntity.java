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
import io.github.term4.polyp.tracking.motion.MotionTracker;
import io.github.term4.polyp.world.MechanicsWorld;
import net.minestom.server.collision.PhysicsResult;
import net.minestom.server.event.entity.projectile.ProjectileCollideWithEntityEvent;
import net.minestom.server.event.EventDispatcher;
import net.minestom.server.collision.EntityCollisionResult;
import net.minestom.server.coordinate.Pos;
import net.minestom.server.coordinate.Vec;
import net.minestom.server.entity.Entity;
import net.minestom.server.entity.EntityType;
import net.minestom.server.entity.LivingEntity;
import net.minestom.server.entity.metadata.projectile.FireworkRocketMeta;
import net.minestom.server.item.ItemStack;
import net.minestom.server.item.Material;
import net.minestom.server.network.packet.server.play.EntityStatusPacket;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/** {@code FireworkRocketEntity}: shot at an angle (crossbow) it flies straight, set off from a block it climbs, and
 *  ridden it follows its holder. It bursts at the end of its fuse or on a hit. */
public class FireworkEntity extends ManagedProjectile {

    private static final byte BURST = 17;

    private final ProjectileTypeConfig.@Nullable Rocket rocket;
    private ItemStack item = ItemStack.of(Material.FIREWORK_ROCKET);
    private int life;
    private int fuse;
    private boolean burst;
    private boolean climbing;
    private @Nullable LivingEntity holder;
    private boolean wallLastMove;
    private Vec flight = Vec.ZERO;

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

    /** Climbs as one set off from a block. Call before its first tick. */
    public void climb() {
        climbing = true;
        if (getEntityMeta() instanceof FireworkRocketMeta meta) meta.setShotAtAngle(false);
    }

    /** Rides {@code holder}. Call before its first tick. */
    public void attachTo(LivingEntity holder) {
        this.holder = holder;
        if (getEntityMeta() instanceof FireworkRocketMeta meta) {
            meta.setShotAtAngle(false);
            meta.setShooter(holder);
        }
    }

    public @Nullable LivingEntity holder() { return holder; }

    @Override
    protected void beforeStep() {
        if (holder != null) {
            // the holder's client boosts itself; this keeps the server's copy of its motion in step
            ProjectileTypeConfig.Boost boost = rocket != null ? rocket.boost() : null;
            if (boost != null && holder.isFlyingWithElytra()) {
                MotionTracker.push(holder, boost.of(holder.getPosition().direction(), MotionTracker.trackedMotion(holder)));
            }
            refreshPosition(holder.getPosition().withView(getPosition()), false, false);
            return;
        }
        ProjectileTypeConfig.Climb c = climbing && rocket != null ? rocket.climb() : null;
        if (c != null) {
            double a = wallLastMove ? c.wallAccel() : c.accel();
            setVelocityBt(velocityBt.mul(a, 1, a).add(0, c.rise(), 0));
        }
        wallLastMove = false;
        flight = velocityBt;
    }

    @Override
    protected void movementTick() {
        if (holder == null) super.movementTick();
        else ridingRay(holder);
    }

    // ridden, the rocket never moves itself: the hit ray runs along the holder's motion, which never leaves the holder
    private void ridingRay(LivingEntity holder) {
        MechanicsWorld world = MechanicsWorld.of(this);
        Pos from = getPosition();
        Vec motion = MotionTracker.trackedMotion(holder);
        if (motion.isZero()) return;
        PhysicsResult blocks = world.sweepLoaded(collisionBox(), from, motion, null, true);
        double margin = entityHitMargin();
        for (EntityCollisionResult hit : world.sweepEntities(collisionBox().growSymmetrically(margin, margin, margin),
                from, motion, 3, e -> e != this && e != holder && canHit(e), blocks)) {
            if (!contacts(hit.entity(), from, motion)) continue;
            var event = new ProjectileCollideWithEntityEvent(this, hit.collisionPoint().asPos(), hit.entity());
            EventDispatcher.call(event);
            if (!event.isCancelled()) {
                onHit(hit.entity());
                burst();
                return;
            }
        }
        if (blocks.hasCollision() && stickOnBlockContact()) burst();
    }

    @Override
    protected boolean stickOnBlockContact() {
        return rocket == null || rocket.burstsOnBlock().test(item);
    }

    // vanilla puts the pre-move motion back, so a wall never slows it
    @Override
    protected void onBlockClip(PhysicsResult physics) {
        wallLastMove = physics.collisionX() || physics.collisionZ();
        setVelocityBt(flight);
    }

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
        if (holder != null && !holder.isDead()) hurt(s, holder, (float) damage, center);
        for (Entity e : MechanicsWorld.of(this).nearbyEntities(center, r.radius() + 2)) {
            if (!(e instanceof LivingEntity target) || target == holder || target.isDead()) continue;
            double d = center.distance(target.getPosition());
            if (d > r.radius() || r.lineOfSight() && !seen(center, target)) continue;
            hurt(s, target, (float) (damage * r.falloff().applyAsDouble((r.radius() - d) / r.radius())), center);
        }
    }

    private void hurt(Services s, LivingEntity target, float amount, Pos center) {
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

    // the feet, then mid-body
    private boolean seen(Pos center, LivingEntity target) {
        MechanicsWorld world = MechanicsWorld.of(this);
        Pos feet = target.getPosition();
        return Sight.clear(world, center, feet)
                || Sight.clear(world, center, feet.add(0, target.getBoundingBox().height() * 0.5, 0));
    }
}
