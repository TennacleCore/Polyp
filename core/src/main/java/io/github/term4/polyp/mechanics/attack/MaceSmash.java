package io.github.term4.polyp.mechanics.attack;

import io.github.term4.polyp.Services;
import io.github.term4.polyp.api.event.attack.MaceSmashEvent;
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
import net.minestom.server.event.EventDispatcher;
import net.minestom.server.item.ItemStack;
import net.minestom.server.property.ServerProperties;
import net.minestom.server.sound.SoundEvent;
import org.jetbrains.annotations.Nullable;

/** {@code MaceItem}: a falling hit adds damage by the fall and shoves everything near the victim away. */
public final class MaceSmash {

    private MaceSmash() {}

    public static final Key DENSITY = Key.key("minecraft:density");
    public static final Key WIND_BURST = Key.key("minecraft:wind_burst");

    /** A smash under way: its bonus is in the hit's damage, the rest lands after it. */
    public record Smash(MaceConfig config, double fall, float bonus, boolean shove, boolean windBurst) {

        /** {@code hurtEnemy} then {@code postHurtEnemy}, on a landed smash. */
        public void land(LivingEntity attacker, Entity victim, Services services) {
            KnockbackSystem knockback = services.knockback();
            if (config.stopsFall()) {
                // calculateImpactPosition: an earlier impulse below the attacker still counts
                Double impact = FallDamage.impulseImpactY(attacker);
                double y = attacker.getPosition().y();
                FallDamage.ignoreFallAbove(attacker, impact != null && impact <= y ? impact : y);
                if (knockback != null) {
                    Vec motion = VelocityRule.tracked(attacker, services);
                    knockback.deliver(attacker, perSecond(new Vec(motion.x(), 0.01, motion.z())));
                }
            }
            SoundEvent sound = !victim.isOnGround() ? SoundEvent.ITEM_MACE_SMASH_AIR
                    : fall > config.heavyFall() ? SoundEvent.ITEM_MACE_SMASH_GROUND_HEAVY : SoundEvent.ITEM_MACE_SMASH_GROUND;
            if (!attacker.isSilent()) Fx.play(services, Fx.MACE_SMASH, FxContext.of(attacker).withDetail(sound));
            Pos feet = victim.getPosition();
            Fx.play(services, Fx.MACE_DUST, FxContext.at(MechanicsWorld.of(victim), feet.sub(0, 0.2, 0), attacker));
            if (shove) shove(attacker, victim, services, knockback);
            if (windBurst) windBurst(attacker, services);
            if (config.stopsFall()) FallDamage.resetFallDistance(attacker);
        }

        // a post_attack explode at the attacker, sourceless so it throws them too
        private void windBurst(LivingEntity attacker, Services services) {
            int level = Enchants.level(attacker.getItemInMainHand(), WIND_BURST);
            ExplosionSystem explosion = services.explosion();
            if (level <= 0 || explosion == null || attacker instanceof Player p && p.isFlying()) return;
            Blast blast = config.windBurst().apply(level);
            if (blast == null) return;
            explosion.explode(MechanicsWorld.of(attacker), attacker.getPosition(), (float) config.windBurstRadius(), null, null, blast);
        }

        private void shove(LivingEntity attacker, Entity victim, Services services, @Nullable KnockbackSystem knockback) {
            if (victim.getInstance() == null) return;
            double radius = config.radius();
            for (Entity nearby : victim.getInstance().getNearbyEntities(victim.getPosition(), radius + 3.0)) {
                if (nearby == attacker || nearby == victim || !(nearby instanceof LivingEntity living)) continue;
                if (nearby.getEntityMeta() instanceof ArmorStandMeta stand && stand.isMarker()) continue;
                if (nearby instanceof Player p && (p.getGameMode() == GameMode.SPECTATOR || p.getGameMode() == GameMode.CREATIVE && p.isFlying())) continue;
                if (!inflatedBox(victim, nearby, radius) || victim.getPosition().distanceSquared(nearby.getPosition()) > radius * radius) continue;
                if (!WorldPolicy.canAffect(attacker, nearby)) continue;
                Vec direction = nearby.getPosition().sub(victim.getPosition()).asVec();
                double power = (radius - direction.length()) * config.power() * (fall > config.heavyFall() ? 2 : 1)
                        * (1.0 - living.getAttributeValue(Attribute.KNOCKBACK_RESISTANCE));
                if (power <= 0.0) continue;
                Vec flat = direction.normalize().mul(power);
                // Entity.push adds, and y is the flat power whatever the distance
                Vec add = new Vec(flat.x(), config.power(), flat.z());
                if (nearby instanceof Player && knockback != null) {
                    knockback.deliver(nearby, perSecond(VelocityRule.tracked(nearby, services).add(add)));
                } else {
                    nearby.setVelocity(nearby.getVelocity().add(perSecond(add)));
                }
            }
        }
    }

    /** A falling hit with a smashing weapon, past the {@link MaceSmashEvent}; null = a plain hit. */
    public static @Nullable Smash smash(Entity attacker, Entity victim, @Nullable ItemStack item, @Nullable MaceConfig config) {
        if (config == null || item == null || !config.weapon().test(item) || !(attacker instanceof LivingEntity living)) return null;
        double fall = FallDamage.fallDistance(living);
        if (fall <= config.minFall() || living.isFlyingWithElytra()) return null;
        MaceSmashEvent event = new MaceSmashEvent(living, victim, item, fall, config.damage().bonus(living, item, fall));
        EventDispatcher.call(event);
        if (event.isCancelled()) return null;
        return new Smash(config, fall, event.bonus(), event.shove(), event.windBurst());
    }

    // getEntitiesOfClass(victim box inflated by the radius)
    private static boolean inflatedBox(Entity victim, Entity nearby, double radius) {
        var t = victim.getBoundingBox();
        var n = nearby.getBoundingBox();
        Pos tp = victim.getPosition(), np = nearby.getPosition();
        return np.x() + n.minX() < tp.x() + t.maxX() + radius && np.x() + n.maxX() > tp.x() + t.minX() - radius
                && np.y() + n.minY() < tp.y() + t.maxY() + radius && np.y() + n.maxY() > tp.y() + t.minY() - radius
                && np.z() + n.minZ() < tp.z() + t.maxZ() + radius && np.z() + n.maxZ() > tp.z() + t.minZ() - radius;
    }

    private static Vec perSecond(Vec perTick) {
        return perTick.mul(ServerProperties.SERVER_TICKS_PER_SECOND.get());
    }
}
