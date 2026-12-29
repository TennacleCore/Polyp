package io.github.term4.polyp.presets.vanilla;

import io.github.term4.polyp.MechanicsKeys;
import io.github.term4.polyp.Services;
import io.github.term4.polyp.fx.Fx;
import io.github.term4.polyp.fx.FxContext;
import io.github.term4.polyp.item.Enchants;
import io.github.term4.polyp.mechanics.attack.AttackSteps;
import io.github.term4.polyp.mechanics.attack.AttackSystem;
import io.github.term4.polyp.mechanics.attack.Lunge;
import io.github.term4.polyp.mechanics.attribute.Attribute;
import io.github.term4.polyp.mechanics.attribute.AttributeSystem;
import io.github.term4.polyp.mechanics.attribute.combat.CombatFacts;
import io.github.term4.polyp.mechanics.damage.DamageSnapshot;
import io.github.term4.polyp.mechanics.damage.DamageSystem;
import io.github.term4.polyp.mechanics.damage.DamageSystem.DamageOutcome;
import io.github.term4.polyp.mechanics.damage.Hurtable;
import io.github.term4.polyp.mechanics.damage.types.melee.MeleeDamage;
import io.github.term4.polyp.mechanics.knockback.KnockbackConfig;
import io.github.term4.polyp.mechanics.knockback.KnockbackSnapshot;
import io.github.term4.polyp.mechanics.knockback.KnockbackSystem;
import io.github.term4.polyp.tracking.AttackStrengthTracker;
import io.github.term4.polyp.tracking.motion.MotionTracker;
import io.github.term4.polyp.util.HeldItems;
import io.github.term4.polyp.util.geometry.Aabb;
import io.github.term4.polyp.world.MechanicsWorld;
import io.github.term4.polyp.world.WorldPolicy;
import net.minestom.server.collision.BoundingBox;
import net.minestom.server.collision.PhysicsResult;
import net.minestom.server.component.DataComponents;
import net.minestom.server.coordinate.Pos;
import net.minestom.server.coordinate.Vec;
import net.minestom.server.entity.Entity;
import net.minestom.server.entity.GameMode;
import net.minestom.server.entity.LivingEntity;
import net.minestom.server.entity.Player;
import net.minestom.server.entity.PlayerHand;
import net.minestom.server.event.player.PlayerUseItemEvent;
import net.minestom.server.item.ItemStack;
import net.minestom.server.item.component.AttackRange;
import net.minestom.server.item.component.KineticWeapon;
import net.minestom.server.item.component.PiercingWeapon;
import net.minestom.server.sound.SoundEvent;
import net.minestom.server.tag.Tag;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** 26.x spears: the jab ({@code PiercingWeapon.attack}) and the held charge ({@code KineticWeapon.damageEntities}). */
final class Spears {

    private Spears() {}

    // vanilla's cannotAttackWithItem(item, 5)
    private static final int CHARGE_TOLERANCE = 5;
    // Item.getUseDuration for a kinetic weapon
    private static final int USE_TICKS = 72000;
    private static final BoundingBox POINT = new BoundingBox(Vec.ZERO, Vec.ZERO);
    // LivingEntity.recentKineticEnemies: entity id -> the tick it was stabbed
    private static final Tag<Map<Integer, Long>> STABBED = Tag.<Map<Integer, Long>>Transient("polyp:spear-stabbed");

    static void jab(Player player, Services services) {
        if (player.getGameMode() == GameMode.SPECTATOR) return;
        ItemStack item = player.getItemInMainHand();
        PiercingWeapon weapon = item.get(DataComponents.PIERCING_WEAPON);
        if (weapon == null) return;
        AttributeSystem attrs = services.attributes();
        if (AttackStrengthTracker.belowMinimum(player, item, CHARGE_TOLERANCE, attrs)) return;
        float strength = AttackStrengthTracker.strength(player, attrs);
        boolean hit = false;
        for (Entity target : along(player, range(player, item))) {
            float amount = MeleeDamage.INSTANCE.snapshot(player, target, false, item, services, strength).amount();
            hit |= stab(player, item, target, amount, true, weapon.dealsKnockback(), services);
        }
        AttackStrengthTracker.reset(player);
        AttackSystem attacks = services.attack();
        var resolved = attacks != null ? attacks.resolvedFor(player) : null;
        if (resolved != null) Lunge.after(player, item, resolved.lunge(), services);
        if (hit && weapon.hitSound() != null) Fx.play(services, Fx.SPEAR_SOUND, FxContext.of(player).withDetail(weapon.hitSound()));
        if (weapon.sound() != null) Fx.play(services, Fx.SPEAR_SOUND, FxContext.of(player).withDetail(weapon.sound()));
        HeldItems.useSwing(player, PlayerHand.MAIN);
    }

    static void startKinetic(PlayerUseItemEvent event, Services services) {
        KineticWeapon weapon = event.getItemStack().get(DataComponents.KINETIC_WEAPON);
        if (weapon == null || event.getItemUseTime() > 0) return;
        event.setItemUseTime(USE_TICKS);
        event.getPlayer().setTag(STABBED, new HashMap<>());
        if (weapon.sound() != null) Fx.play(services, Fx.SPEAR_SOUND, FxContext.of(event.getPlayer()).withDetail(weapon.sound()));
    }

    static void kineticTick(Player player, Services services) {
        PlayerHand hand = player.getItemUseHand();
        if (hand == null) return;
        ItemStack item = player.getItemInHand(hand);
        KineticWeapon weapon = item.get(DataComponents.KINETIC_WEAPON);
        if (weapon == null) return;
        int used = (int) player.getCurrentItemUseTime() - weapon.delayTicks();
        if (used < 0) return;
        Vec look = player.getPosition().direction();
        double speed = look.dot(motion(player));
        double base = player.getAttribute(net.minestom.server.entity.attribute.Attribute.ATTACK_DAMAGE).getBaseValue();
        Map<Integer, Long> stabbed = player.getTag(STABBED);
        if (stabbed == null) player.setTag(STABBED, stabbed = new HashMap<>());
        long now = MechanicsWorld.of(player).worldAge();
        boolean affected = false;
        for (Entity target : along(player, range(player, item))) {
            Long at = stabbed.get(target.getEntityId());
            if (at != null && now - at < weapon.contactCooldownTicks()) continue;
            stabbed.put(target.getEntityId(), now);
            double relative = Math.max(0.0, speed - look.dot(motion(target)));
            boolean knockback = meets(weapon.knockbackConditions(), used, speed, relative);
            boolean damage = meets(weapon.damageConditions(), used, speed, relative);
            if (!knockback && !damage) continue;
            float amount = (float) base + (float) Math.floor(relative * weapon.damageMultiplier()) + flat(player, target, item, services);
            affected |= stab(player, item, target, amount, damage, knockback, services);
        }
        if (affected) player.triggerStatus((byte) 2);
    }

    private static boolean meets(KineticWeapon.@Nullable Condition c, int used, double speed, double relative) {
        return c != null && used <= c.maxDurationTicks() && speed >= c.minSpeed() && relative >= c.minRelativeSpeed();
    }

    // KineticWeapon.getMotion: blocks per second
    private static Vec motion(Entity entity) {
        return entity instanceof Player ? MotionTracker.positionDelta(entity).mul(20.0) : entity.getVelocity();
    }

    /** {@code Player.stabAttack}; {@code amount} already carries the charge where one applies. */
    private static boolean stab(Player attacker, ItemStack item, Entity target, float amount, boolean dealsDamage,
                                boolean dealsKnockback, Services services) {
        float magic = flat(attacker, target, item, services);
        float healthBefore = target instanceof LivingEntity living ? living.getHealth() : 0f;
        DamageSystem dmg = services.damage();
        DamageOutcome result = !dealsDamage ? DamageOutcome.BLOCKED : dmg == null ? DamageOutcome.FRESH_DAMAGE
                : dmg.apply(DamageSnapshot.of(target, MeleeDamage.INSTANCE).withSource(attacker).withItem(item).withAmount(amount)
                .withVanillaType(MeleeDamage.itemType(item)));
        if (dealsKnockback && target instanceof LivingEntity) push(attacker, target, item, result, services);
        if (!result.landed() && !dealsKnockback) return false;
        if (magic > 0) Fx.play(services, Fx.MAGIC_CRIT, FxContext.of(attacker, target));
        if (target instanceof LivingEntity living) {
            Pos at = living.getPosition().add(0, living.getBoundingBox().height() * 0.5, 0);
            Fx.play(services, Fx.ATTACK_HEARTS, FxContext.at(MechanicsWorld.of(living), at, attacker)
                    .withDetail(healthBefore - living.getHealth()));
        }
        return true;
    }

    // a fixed 0.4 push along the yaw, then the item's Knockback level; the hurt push only for a type outside #no_knockback
    private static void push(Player attacker, Entity target, ItemStack item, DamageOutcome result, Services services) {
        KnockbackSystem kb = services.knockback();
        KnockbackConfig scoped = services.profiles().resolve(target, MechanicsKeys.KNOCKBACK);
        if (kb == null || scoped == null) return;
        KnockbackConfig fixed = Knockback.sweep(scoped);
        var type = MeleeDamage.itemType(item);
        boolean hurtPush = result == DamageOutcome.FRESH_DAMAGE && !DamageSnapshot.noKnockback(type != null ? type : MeleeDamage.INSTANCE.minecraftType());
        kb.apply(new KnockbackSnapshot(target, true, attacker, null, null,
                hurtPush ? fixed : Knockback.secondPushOnly(fixed), 1));
        double level = AttackSteps.knockbackLevel(attacker, item);
        if (level > 0) kb.apply(new KnockbackSnapshot(target, true, attacker, null, null, Knockback.secondPushOnly(scoped), level));
        MotionTracker.scaleHorizontalResidual(attacker, 0.6);
        attacker.setSprinting(false);
    }

    private static float flat(Player attacker, Entity target, ItemStack item, Services services) {
        AttributeSystem attrs = services.attributes();
        if (attrs == null) return 0f;
        return (float) attrs.context(attacker, item).with(CombatFacts.TARGET, target).value(Attribute.MELEE_FLAT_ADD, 0);
    }

    private static AttackRange range(Player player, ItemStack item) {
        AttackRange range = item.get(DataComponents.ATTACK_RANGE);
        if (range != null) return range;
        float reach = (float) player.getAttributeValue(net.minestom.server.entity.attribute.Attribute.ENTITY_INTERACTION_RANGE);
        return new AttackRange(0f, reach, 0f, reach, 0f, 1f);
    }

    /** {@code ProjectileUtil.getHitEntitiesAlong}: every body the look meets between the item's reaches, short of a wall. */
    static List<Entity> along(Player attacker, AttackRange range) {
        List<Entity> hits = new ArrayList<>();
        Pos pos = attacker.getPosition();
        Pos eye = pos.add(0, attacker.getEyeHeight(), 0);
        Vec look = pos.direction();
        double forward = Math.max(0.0, MotionTracker.positionDelta(attacker).dot(look));
        Vec from = Vec.fromPoint(eye).add(look.mul(range.effectiveMinReach(attacker)));
        Vec to = Vec.fromPoint(eye).add(look.mul(range.effectiveMaxReach(attacker) + forward));
        MechanicsWorld world = MechanicsWorld.of(attacker);
        PhysicsResult wall = world.sweep(POINT, eye, to.sub(Vec.fromPoint(eye)), null, false);
        if (wall.hasCollision()) {
            to = Vec.fromPoint(wall.newPosition());
            if (eye.distanceSquared(to) < eye.distanceSquared(from)) return hits;
        }
        Vec segment = to.sub(from);
        double length = segment.length();
        float margin = range.hitboxMargin();
        for (Entity entity : world.nearbyEntities(eye, range.effectiveMaxReach(attacker) + forward + margin + 2.0)) {
            if (!canHit(attacker, entity)) continue;
            Aabb box = Aabb.of(entity.getBoundingBox(), entity.getPosition(), 0);
            if (box.rayDistance(from.x(), from.y(), from.z(), segment.x(), segment.y(), segment.z(), length) >= 0) {
                hits.add(entity);
                continue;
            }
            if (margin <= 0) continue;
            double entry = Aabb.of(entity.getBoundingBox(), entity.getPosition(), margin)
                    .rayDistance(from.x(), from.y(), from.z(), segment.x(), segment.y(), segment.z(), length);
            if (entry >= 0 && reachesFromMargin(world, box, from.add(segment.normalize().mul(entry)))) hits.add(entity);
        }
        return hits;
    }

    // a margin hit only counts where the line from it to the body's center meets the body before a block
    private static boolean reachesFromMargin(MechanicsWorld world, Aabb box, Vec at) {
        Vec center = new Vec((box.minX() + box.maxX()) / 2, (box.minY() + box.maxY()) / 2, (box.minZ() + box.maxZ()) / 2);
        Vec toward = center.sub(at);
        PhysicsResult wall = world.sweep(POINT, new Pos(at.x(), at.y(), at.z()), toward, null, false);
        if (wall.hasCollision()) toward = Vec.fromPoint(wall.newPosition()).sub(at);
        double reach = toward.length();
        return reach > 1e-9 && box.rayDistance(at.x(), at.y(), at.z(), toward.x(), toward.y(), toward.z(), reach) >= 0;
    }

    // PiercingWeapon.canHitEntity
    private static boolean canHit(Player attacker, Entity entity) {
        if (entity == attacker || entity.isRemoved()) return false;
        if (entity instanceof LivingEntity living ? living.isDead() : !(entity instanceof Hurtable)) return false;
        if (entity instanceof Player p && p.getGameMode() == GameMode.SPECTATOR) return false;
        return WorldPolicy.canAffect(attacker, entity);
    }
}
