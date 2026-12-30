package io.github.term4.polyp.presets.vanilla;

import io.github.term4.polyp.MechanicsKeys;
import io.github.term4.polyp.Services;
import io.github.term4.polyp.api.event.attack.AttackEvent;
import io.github.term4.polyp.fx.Fx;
import io.github.term4.polyp.fx.FxContext;
import io.github.term4.polyp.item.Enchants;
import io.github.term4.polyp.mechanics.attack.AttackConfig;
import io.github.term4.polyp.mechanics.attack.AttackSteps;
import io.github.term4.polyp.mechanics.attack.Lunge;
import io.github.term4.polyp.mechanics.attack.LungeConfig;
import io.github.term4.polyp.mechanics.attack.MaceSmash;
import io.github.term4.polyp.mechanics.attack.MaceConfig;
import io.github.term4.polyp.mechanics.attack.Riptide;
import io.github.term4.polyp.mechanics.attack.RiptideConfig;
import io.github.term4.polyp.mechanics.explosion.Blast;
import io.github.term4.polyp.util.BlockContact;
import io.github.term4.polyp.util.weather.Rain;
import net.minestom.server.sound.SoundEvent;
import io.github.term4.polyp.mechanics.attribute.Attribute;
import io.github.term4.polyp.mechanics.attribute.AttributeSystem;
import io.github.term4.polyp.mechanics.attribute.combat.CombatFacts;
import io.github.term4.polyp.mechanics.damage.DamageSnapshot;
import io.github.term4.polyp.mechanics.damage.DamageSystem;
import io.github.term4.polyp.mechanics.damage.DamageSystem.DamageOutcome;
import io.github.term4.polyp.mechanics.damage.types.melee.MeleeDamage;
import io.github.term4.polyp.mechanics.knockback.KnockbackConfig;
import io.github.term4.polyp.tracking.motion.MotionTracker;
import io.github.term4.polyp.world.MechanicsWorld;
import io.github.term4.polyp.world.WorldPolicy;
import net.kyori.adventure.key.Key;
import net.minestom.server.collision.BoundingBox;
import net.minestom.server.coordinate.Pos;
import net.minestom.server.entity.Entity;
import net.minestom.server.entity.LivingEntity;
import net.minestom.server.entity.metadata.other.ArmorStandMeta;
import net.minestom.server.component.DataComponents;
import net.minestom.server.entity.Player;
import net.minestom.server.event.player.PlayerUseItemEvent;
import net.minestom.server.item.ItemStack;
import net.minestom.server.item.Material;
import net.minestom.server.registry.RegistryTag;
import org.jetbrains.annotations.Nullable;
import java.util.List;

/** 26.x melee ({@code Player.attack}): the charge, the full-strength sprint hit, sweeps, and two-step knockback. */
public final class Attack {

    private Attack() {}

    public static AttackConfig config() {
        return AttackConfig.builder()
                .enabled(true)
                .ruleset(ruleset())
                .criticalRule(AttackEvent.CriticalRule.modern())
                .fullHitScale(AttackConfig.VANILLA_FULL_HIT_SCALE)
                .reachPadding(AttackConfig.VANILLA_REACH_PADDING)
                .suppressSprintResetEcho(false)
                .charge(true)
                .weaponUses(true)
                .riptide(riptide())
                .mace(mace())
                .lunge(lunge())
                .deadHitTicks(AttackConfig.MODERN_DEAD_HIT_TICKS)
                .build();
    }

    /** {@code MaceItem.getAttackDamageBonus}: 4 a block to 3, 2 a block to 8, then 1; Density adds half a level a block. */
    public static MaceConfig mace() {
        return new MaceConfig(item -> item.material() == Material.MACE, 1.5F, (attacker, weapon, fall) -> {
            double damage = fall <= 3.0 ? 4.0 * fall : fall <= 8.0 ? 12.0 + 2.0 * (fall - 3.0) : 22.0 + fall - 8.0;
            int density = Enchants.level(weapon, MaceSmash.DENSITY);
            return (float) (damage + (density > 0 ? 0.5 * density * fall : 0.0));
        }, 5.0F, 3.5, 0.7, true, Blast::windBurst, 3.5);
    }

    /** {@code enchantment/lunge.json}. */
    public static LungeConfig lunge() {
        return new LungeConfig(Key.key("minecraft:lunge"), level -> 0.458 * level, level -> 4.0 * level, 1, 7, 10,
                List.of(SoundEvent.ITEM_SPEAR_LUNGE_1, SoundEvent.ITEM_SPEAR_LUNGE_2, SoundEvent.ITEM_SPEAR_LUNGE_3));
    }

    private static final SoundEvent[] RIPTIDE_SOUNDS = {
            SoundEvent.ITEM_TRIDENT_RIPTIDE_1, SoundEvent.ITEM_TRIDENT_RIPTIDE_2, SoundEvent.ITEM_TRIDENT_RIPTIDE_3};

    /** {@code Entity.isInWaterOrRain}, overworld sea level. */
    public static RiptideConfig riptide() {
        Rain rain = new Rain(0.2F, Rain.Sky.MOTION_BLOCKING, Rain.Climate.biome(63));
        RiptideConfig.Condition wet = (player, trident) -> BlockContact.inWater(player) || rain.reaches(player);
        return RiptideConfig.builder()
                .canDraw(wet.and(RiptideConfig.Condition.INTACT))
                .canRelease(wet.and(RiptideConfig.Condition.INTACT).and((player, trident) -> player.getVehicle() == null))
                .wear(1)
                .minDrawTicks(10)
                .spinTicks(20)
                .spinDamage(8.0F)
                .onSpinHit(RiptideConfig.SpinHit.ATTACK)
                .sound(level -> RIPTIDE_SOUNDS[Math.min(level, RIPTIDE_SOUNDS.length) - 1])
                .build();
    }

    public static AttackEvent.AttackRule.Ruleset ruleset() {
        return ModernAttack::new;
    }

    private static final RegistryTag<Material> SWORDS = Material.staticRegistry().getTag(Key.key("minecraft:swords"));

    private record ModernAttack(Services services) implements AttackEvent.AttackRule {
        @Override public void processAttack(AttackEvent event) {
            // handleAttack ignores a swing with a piercing weapon: the stab does its work
            if (event.item() != null && event.item().has(DataComponents.PIERCING_WEAPON)) return;
            AttackSteps.hold(event, services, () -> land(event));
        }

        @Override public void processStab(Player player) { Spears.jab(player, services); }
        @Override public void startKinetic(PlayerUseItemEvent event) { Spears.startKinetic(event, services); }
        @Override public void kineticTick(Player player) { Spears.kineticTick(player, services); }

        private void land(AttackEvent event) {
            Entity target = event.target();
            boolean sprintHit = event.fullStrength() && event.attackerSprinting();
            if (sprintHit) Fx.play(services, Fx.ATTACK_KNOCKBACK, FxContext.of(event.attacker()));
            float healthBefore = target instanceof LivingEntity living ? living.getHealth() : 0f;
            MaceSmash.Smash smash = MaceSmash.smash(event.attacker(), target, event.item(), event.resolvedConfig().mace());
            var vanillaType = smash != null ? net.minestom.server.entity.damage.DamageType.MACE_SMASH : MeleeDamage.itemType(event.item());
            DamageOutcome result = AttackSteps.damage(event, services, smash != null ? smash.bonus() : 0f,
                    Riptide.spinDamage(event.attacker()), vanillaType);
            if (!result.landed()) {
                Fx.play(services, Fx.ATTACK_NODAMAGE, FxContext.of(event.attacker()));
                lunge(event);
                return;
            }
            double level = AttackSteps.knockbackLevel(event.attacker(), event.item()) + (sprintHit ? 1 : 0);
            push(event, target, vanillaType != null && DamageSnapshot.noKnockback(vanillaType) ? DamageOutcome.OVERDAMAGE : result, level, null);
            if (level > 0) AttackSteps.afterHit(event, true);
            boolean sweep = sweeps(event, sprintHit);
            if (sweep) sweep(event);
            if (!event.critical() && !sweep) {
                Fx.play(services, event.fullStrength() ? Fx.ATTACK_STRONG : Fx.ATTACK_WEAK, FxContext.of(event.attacker()));
            }
            AttackSteps.sparkles(event, services, event.strength() > 0 && AttackSteps.magic(event, services));
            if (smash != null && target instanceof LivingEntity && event.attacker() instanceof LivingEntity attacker) {
                smash.land(attacker, target, services);
            }
            AttackSteps.wear(event, services);
            AttributeSystem.postAttack(services, target, event.attacker());
            if (target instanceof LivingEntity living) hearts(event, living, healthBefore - living.getHealth());
            lunge(event);
        }

        private void lunge(AttackEvent event) {
            if (event.attacker() instanceof LivingEntity attacker && event.item() != null) {
                Lunge.after(attacker, event.item(), event.resolvedConfig().lunge(), services);
            }
        }

        private void hearts(AttackEvent event, LivingEntity victim, float taken) {
            Pos at = victim.getPosition().add(0, victim.getBoundingBox().height() * 0.5, 0);
            Fx.play(services, Fx.ATTACK_HEARTS,
                    FxContext.at(MechanicsWorld.of(victim), at, event.attacker()).withDetail(taken));
        }

        // a fresh hit pushes twice; an overdamage hit only the second time, and only with a level
        private void push(AttackEvent event, Entity victim, DamageOutcome result, double level, @Nullable KnockbackConfig shape) {
            if (result == DamageOutcome.FRESH_DAMAGE) {
                AttackSteps.knockback(event, victim, services, level, shape);
            } else if (level > 0) {
                KnockbackConfig scoped = shape != null ? shape : services.profiles().resolve(victim, MechanicsKeys.KNOCKBACK);
                if (scoped != null) AttackSteps.knockback(event, victim, services, level, Knockback.secondPushOnly(scoped));
            }
        }

        // Player.isSweepAttack: a full, plain, grounded, slow swing with a sword
        private boolean sweeps(AttackEvent event, boolean sprintHit) {
            if (!event.fullStrength() || event.critical() || sprintHit) return false;
            if (!(event.attacker() instanceof LivingEntity attacker) || !MotionTracker.onGround(attacker)) return false;
            double speed = attacker.getAttributeValue(net.minestom.server.entity.attribute.Attribute.MOVEMENT_SPEED) * 2.5;
            var moved = MotionTracker.positionDelta(attacker);
            if (moved.x() * moved.x() + moved.z() * moved.z() >= speed * speed) return false;
            ItemStack held = attacker.getItemInMainHand();
            return SWORDS != null && SWORDS.contains(held.material());
        }

        // Player.doSweepAttack: 1 + ratio x the swing's base on each body beside the target, at the charge
        private void sweep(AttackEvent event) {
            Entity target = event.target();
            if (target == null || !(event.attacker() instanceof LivingEntity attacker)) return;
            Fx.play(services, Fx.ATTACK_SWEEP, FxContext.of(attacker));
            DamageSystem dmg = services.damage();
            if (dmg == null) return;
            float base = (float) attacker.getAttributeValue(net.minestom.server.entity.attribute.Attribute.SWEEPING_DAMAGE_RATIO)
                    * swingBase(event) + 1f;
            KnockbackConfig scoped = services.profiles().resolve(target, MechanicsKeys.KNOCKBACK);
            for (Entity nearby : target.getInstance().getNearbyEntities(target.getPosition(), 4.0)) {
                if (nearby == attacker || nearby == target || !(nearby instanceof LivingEntity living)) continue;
                if (nearby.getEntityMeta() instanceof ArmorStandMeta stand && stand.isMarker()) continue;
                if (!beside(target, nearby)) continue;
                if (attacker.getPosition().distanceSquared(nearby.getPosition()) >= 9.0) continue;
                if (!WorldPolicy.canAffect(attacker, nearby)) continue;
                float amount = (base + enchantBonus(attacker, living, event.item())) * event.strength();
                DamageOutcome result = dmg.apply(DamageSnapshot.of(nearby, MeleeDamage.INSTANCE)
                        .withSource(attacker).withItem(event.item()).withAmount(amount));
                if (!result.landed()) continue;
                if (scoped != null) push(event, nearby, result, 1, Knockback.sweep(scoped));
                AttributeSystem.postAttack(services, nearby, attacker);
            }
        }

        // getEntitiesOfClass(target box inflated 1, 0.25, 1)
        private static boolean beside(Entity target, Entity nearby) {
            BoundingBox t = target.getBoundingBox(), n = nearby.getBoundingBox();
            Pos tp = target.getPosition(), np = nearby.getPosition();
            return np.x() + n.minX() < tp.x() + t.maxX() + 1.0 && np.x() + n.maxX() > tp.x() + t.minX() - 1.0
                    && np.y() + n.minY() < tp.y() + t.maxY() + 0.25 && np.y() + n.maxY() > tp.y() + t.minY() - 0.25
                    && np.z() + n.minZ() < tp.z() + t.maxZ() + 1.0 && np.z() + n.maxZ() > tp.z() + t.minZ() - 1.0;
        }

        // the swing's own base at this charge, before enchantments: what doSweepAttack is handed
        private float swingBase(AttackEvent event) {
            return MeleeDamage.INSTANCE.snapshot(event.attacker(), event.target(), false, event.item(), services, event.strength())
                    .amount() - enchantBonus(event.attacker(), event.target(), event.item()) * event.strength();
        }

        private float enchantBonus(Entity attacker, Entity victim, @Nullable ItemStack item) {
            AttributeSystem attrs = services.attributes();
            if (attrs == null || !(attacker instanceof LivingEntity le)) return 0f;
            return (float) attrs.context(le, item != null ? item : le.getItemInMainHand())
                    .with(CombatFacts.TARGET, victim).value(Attribute.MELEE_FLAT_ADD, 0);
        }
    }
}
