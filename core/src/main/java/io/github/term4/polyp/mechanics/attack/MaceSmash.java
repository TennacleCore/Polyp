package io.github.term4.polyp.mechanics.attack;

import io.github.term4.polyp.Services;
import io.github.term4.polyp.fx.Fx;
import io.github.term4.polyp.fx.FxContext;
import io.github.term4.polyp.item.Enchants;
import io.github.term4.polyp.mechanics.damage.types.fall.FallDamage;
import io.github.term4.polyp.mechanics.explosion.Blast;
import io.github.term4.polyp.mechanics.explosion.ExplosionSystem;
import io.github.term4.polyp.mechanics.knockback.KnockbackSystem;
import io.github.term4.polyp.tracking.motion.VelocityRule;
import io.github.term4.polyp.world.MechanicsWorld;
import io.github.term4.polyp.world.WorldPolicy;
import net.kyori.adventure.key.Key;
import net.minestom.server.coordinate.Pos;
import net.minestom.server.coordinate.Vec;
import net.minestom.server.entity.Entity;
import net.minestom.server.entity.GameMode;
import net.minestom.server.entity.LivingEntity;
import net.minestom.server.entity.Player;
import net.minestom.server.entity.attribute.Attribute;
import net.minestom.server.entity.metadata.other.ArmorStandMeta;
import net.minestom.server.item.ItemStack;
import net.minestom.server.item.Material;
import net.minestom.server.property.ServerProperties;
import net.minestom.server.sound.SoundEvent;
import org.jetbrains.annotations.Nullable;

/** {@code MaceItem}: a falling hit adds damage by the fall and shoves everything near the victim away. */
public final class MaceSmash {

    private MaceSmash() {}

    public static final Key DENSITY = Key.key("minecraft:density");
    public static final Key WIND_BURST = Key.key("minecraft:wind_burst");
    private static final float WIND_BURST_RADIUS = 3.5F;
    private static final float FALL_THRESHOLD = 1.5F;
    private static final float HEAVY_FALL = 5.0F;
    private static final double RADIUS = 3.5;
    private static final float POWER = 0.7F;

    public static boolean smashes(Entity attacker, @Nullable ItemStack item) {
        return item != null && item.material() == Material.MACE && attacker instanceof LivingEntity living
                && FallDamage.fallDistance(living) > FALL_THRESHOLD && !living.isFlyingWithElytra();
    }

    /** {@code getAttackDamageBonus}: added after the charge, before the crit. */
    public static float bonus(Entity attacker, @Nullable ItemStack item) {
        if (!smashes(attacker, item)) return 0f;
        double fall = FallDamage.fallDistance(attacker);
        double damage = fall <= 3.0 ? 4.0 * fall : fall <= 8.0 ? 12.0 + 2.0 * (fall - 3.0) : 22.0 + fall - 8.0;
        int density = Enchants.level(item, DENSITY);
        return (float) (damage + (density > 0 ? 0.5 * density * fall : 0.0));
    }

    /** {@code hurtEnemy} then {@code postHurtEnemy}, on a landed smash. */
    public static void land(LivingEntity attacker, Entity victim, Services services) {
        float fall = FallDamage.fallDistance(attacker);
        // calculateImpactPosition: an earlier impulse below the attacker still counts
        Double impact = FallDamage.impulseImpactY(attacker);
        double y = attacker.getPosition().y();
        FallDamage.ignoreFallAbove(attacker, impact != null && impact <= y ? impact : y);
        KnockbackSystem knockback = services.knockback();
        if (knockback != null) {
            Vec motion = VelocityRule.tracked(attacker, services);
            knockback.deliver(attacker, perSecond(new Vec(motion.x(), 0.01, motion.z())));
        }
        SoundEvent sound = !victim.isOnGround() ? SoundEvent.ITEM_MACE_SMASH_AIR
                : fall > HEAVY_FALL ? SoundEvent.ITEM_MACE_SMASH_GROUND_HEAVY : SoundEvent.ITEM_MACE_SMASH_GROUND;
        if (!attacker.isSilent()) Fx.play(services, Fx.MACE_SMASH, FxContext.of(attacker).withDetail(sound));
        Pos feet = victim.getPosition();
        Fx.play(services, Fx.MACE_DUST, FxContext.at(MechanicsWorld.of(victim), feet.sub(0, 0.2, 0), attacker));
        shove(attacker, victim, fall, services, knockback);
        windBurst(attacker, services);
        FallDamage.resetFallDistance(attacker);
    }

    // a post_attack explode at the attacker, sourceless so it throws them too
    private static void windBurst(LivingEntity attacker, Services services) {
        int level = Enchants.level(attacker.getItemInMainHand(), WIND_BURST);
        ExplosionSystem explosion = services.explosion();
        if (level <= 0 || explosion == null || attacker instanceof Player p && p.isFlying()) return;
        explosion.explode(MechanicsWorld.of(attacker), attacker.getPosition(), WIND_BURST_RADIUS, null, null, Blast.windBurst(level));
    }

    private static void shove(LivingEntity attacker, Entity victim, float fall, Services services, @Nullable KnockbackSystem knockback) {
        if (victim.getInstance() == null) return;
        for (Entity nearby : victim.getInstance().getNearbyEntities(victim.getPosition(), RADIUS + 3.0)) {
            if (nearby == attacker || nearby == victim || !(nearby instanceof LivingEntity living)) continue;
            if (nearby.getEntityMeta() instanceof ArmorStandMeta stand && stand.isMarker()) continue;
            if (nearby instanceof Player p && (p.getGameMode() == GameMode.SPECTATOR || p.getGameMode() == GameMode.CREATIVE && p.isFlying())) continue;
            if (!inflatedBox(victim, nearby) || victim.getPosition().distanceSquared(nearby.getPosition()) > RADIUS * RADIUS) continue;
            if (!WorldPolicy.canAffect(attacker, nearby)) continue;
            Vec direction = Vec.fromPoint(nearby.getPosition().sub(victim.getPosition()));
            double power = (RADIUS - direction.length()) * POWER * (fall > HEAVY_FALL ? 2 : 1)
                    * (1.0 - living.getAttributeValue(Attribute.KNOCKBACK_RESISTANCE));
            if (power <= 0.0) continue;
            Vec flat = direction.normalize().mul(power);
            // Entity.push adds, and y is the flat 0.7 whatever the power
            Vec add = new Vec(flat.x(), POWER, flat.z());
            if (nearby instanceof Player && knockback != null) {
                knockback.deliver(nearby, perSecond(VelocityRule.tracked(nearby, services).add(add)));
            } else {
                nearby.setVelocity(nearby.getVelocity().add(perSecond(add)));
            }
        }
    }

    // getEntitiesOfClass(victim box inflated 3.5)
    private static boolean inflatedBox(Entity victim, Entity nearby) {
        var t = victim.getBoundingBox();
        var n = nearby.getBoundingBox();
        Pos tp = victim.getPosition(), np = nearby.getPosition();
        return np.x() + n.minX() < tp.x() + t.maxX() + RADIUS && np.x() + n.maxX() > tp.x() + t.minX() - RADIUS
                && np.y() + n.minY() < tp.y() + t.maxY() + RADIUS && np.y() + n.maxY() > tp.y() + t.minY() - RADIUS
                && np.z() + n.minZ() < tp.z() + t.maxZ() + RADIUS && np.z() + n.maxZ() > tp.z() + t.minZ() - RADIUS;
    }

    private static Vec perSecond(Vec perTick) {
        return perTick.mul(ServerProperties.SERVER_TICKS_PER_SECOND.get());
    }
}
