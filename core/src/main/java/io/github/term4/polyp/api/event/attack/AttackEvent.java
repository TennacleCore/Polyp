package io.github.term4.polyp.api.event.attack;

import net.minestom.server.event.player.PlayerUseItemEvent;
import org.jetbrains.annotations.NotNull;
import net.minestom.server.event.trait.EntityEvent;
import io.github.term4.polyp.api.event.CancellableMechanicsEvent;
import io.github.term4.polyp.world.MechanicsWorld;
import io.github.term4.polyp.Services;
import io.github.term4.polyp.mechanics.attack.AttackConfig;
import io.github.term4.polyp.mechanics.attack.AttackConfigResolver;
import io.github.term4.polyp.mechanics.attack.AttackSnapshot;
import io.github.term4.polyp.config.FieldFns;
import io.github.term4.polyp.tracking.motion.FallCheck;
import io.github.term4.polyp.tracking.motion.GroundCheck;
import io.github.term4.polyp.tracking.motion.MotionTracker;
import io.github.term4.polyp.util.BlockContact;
import net.minestom.server.entity.Entity;
import net.minestom.server.entity.LivingEntity;
import net.minestom.server.entity.Player;
import net.minestom.server.item.ItemStack;
import net.minestom.server.potion.PotionEffect;
import org.jetbrains.annotations.Nullable;

/**
 * The main attack phase: fired when a hit is detected and its config resolved, before the ruleset runs. Bracketed by
 * {@link PreAttackEvent} (raw detection) and {@link AttackAppliedEvent} (after the ruleset).
 */
// TODO: allow mobs/other entities, or manual firing
public final class AttackEvent extends CancellableMechanicsEvent<AttackSnapshot> implements EntityEvent {

    private boolean process = true;
    private @Nullable AttackRule.Ruleset ruleset;

    private @Nullable Boolean overrideCritical;
    private @Nullable ItemStack overrideItem;
    private float strength = 1f;

    public AttackEvent(AttackSnapshot snapshot, Services services) {
        super(snapshot, services);
    }

    /** {@code null} = defaults. */
    public @Nullable AttackConfig config() { return finalSnap().config(); }
    public void config(AttackConfig config) { finalSnap(finalSnap().withConfig(config)); }

    private @Nullable AttackSnapshot resolvedFor;
    private @Nullable AttackConfigResolver.ResolvedAttackConfig resolved;

    /** Resolved from {@link #finalSnap()}, so it reflects listener changes; memoized per snapshot (the hit reads it seven times). */
    public AttackConfigResolver.ResolvedAttackConfig resolvedConfig() {
        AttackSnapshot s = finalSnap();
        if (s != resolvedFor) {
            resolved = s.config() != null
                    ? AttackConfigResolver.resolve(s.config(), AttackConfigResolver.AttackContext.of(s, services()))
                    : AttackConfigResolver.ResolvedAttackConfig.defaults();
            resolvedFor = s;
        }
        return resolved;
    }

    /** Whether the attack proceeds to the ruleset ({@code false} = detected but not processed). */
    public boolean process() { return process; }
    public void process(boolean process) { this.process = process; }

    /** Per-hit ruleset override ({@code null} = the config's). */
    public @Nullable AttackRule.Ruleset processor() { return ruleset; }
    public void processor(AttackRule.Ruleset ruleset) { this.ruleset = ruleset; }

    /** Per-hit crit override ({@code null} = let the {@link CriticalRule} decide). */
    public @Nullable Boolean overrideCritical() { return overrideCritical; }
    public void overrideCritical(@Nullable Boolean b) { this.overrideCritical = b; }

    /** Per-hit item override ({@code null} = the attacker's main hand). */
    public @Nullable ItemStack overrideItem() { return overrideItem; }
    public void overrideItem(@Nullable ItemStack item) { this.overrideItem = item; }

    /** The charge read before this hit reset it, 0 to 1; always 1 unless {@link AttackConfig#charge}. */
    public float strength() { return strength; }
    public void strength(float strength) { this.strength = strength; }

    /** Vanilla's {@code > 0.9}: what a crit, a sprint hit's knockback and a sweep need. */
    public boolean fullStrength() { return strength > 0.9F; }

    /** The attacker's sprint as the server holds it. */
    public boolean attackerSprinting() { return attacker().isSprinting(); }

    public Entity attacker() { return finalSnap().attacker(); }
    public @Nullable Entity target() { return finalSnap().target(); }
    /** The attacker's gameplay world. */
    public MechanicsWorld world() { return MechanicsWorld.find(attacker()); }

    /** Vanilla's {@code fallDistance > 0}: moved down since last on the ground. */
    public boolean attackerFallen() {
        return MotionTracker.fallen(attacker());
    }

    public boolean attackerFallen(FallCheck fall) {
        return fall.fallen(attacker());
    }

    /** Off the ground and descending this move. */
    public boolean attackerFalling() {
        return MotionTracker.isFalling(attacker());
    }

    public boolean attackerFlying() {
        return attacker() instanceof Player p && p.isFlying();
    }

    public boolean attackerGrounded(GroundCheck ground) {
        return ground.grounded(attacker());
    }

    public boolean attackerClimbing() {
        return BlockContact.climbing(attacker());
    }

    public boolean attackerInWater() {
        return BlockContact.inWater(attacker());
    }

    public boolean attackerRiding() {
        return attacker().getVehicle() != null;
    }

    /** Vanilla blindness suppresses crits. */
    public boolean attackerBlind() {
        return attacker().getEffectLevel(PotionEffect.BLINDNESS) >= 0;
    }

    /** Whether this is a crit (per {@link CriticalRule}; {@link #overrideCritical(Boolean)} wins). */
    public boolean critical() {
        if (overrideCritical != null) return overrideCritical;
        CriticalRule rule = resolvedConfig().criticalRule();
        return rule != null && rule.isCritical(this);
    }

    /** The attacking item: {@link #overrideItem(ItemStack) override} else the attacker's main hand. */
    public @Nullable ItemStack item() {
        if (overrideItem != null) return overrideItem;
        return attacker() instanceof LivingEntity le ? le.getItemInMainHand() : ItemStack.AIR;
    }

    /**
     * Decides whether a hit is critical (the melee type applies the multiplier). Must not call
     * {@link AttackEvent#critical()} - infinite recursion.
     */
    @FunctionalInterface
    public interface CriticalRule {

        /** Used when a config sets none. */
        CriticalRule DEFAULT = vanilla();

        boolean isCritical(AttackEvent event);

        /** Vanilla 1.8: {@link #airborne} on the client's flag. */
        static CriticalRule vanilla() { return airborne(GroundCheck.CLIENT); }

        /** 1.8's crit, {@code ground} judging the footing. */
        static CriticalRule airborne(GroundCheck ground) { return airborne(ground, FallCheck.SINCE_GROUND); }

        static CriticalRule airborne(GroundCheck ground, FallCheck fall) {
            return e -> e.attackerFallen(fall) && !e.attackerGrounded(ground) && !e.attackerClimbing() && !e.attackerInWater()
                    && !e.attackerBlind() && !e.attackerRiding() && e.target() instanceof LivingEntity;
        }

        /** 26.x: 1.8's on a full charge, never while sprinting, and a rising move packet ends the fall. */
        static CriticalRule modern() { return modern(FallCheck.SINCE_RISE); }

        /** {@link #modern()} with its own fall count: {@link FallCheck#SINCE_GROUND} crits as the client shows. */
        static CriticalRule modern(FallCheck fall) {
            CriticalRule airborne = airborne(GroundCheck.CLIENT, fall);
            return e -> e.fullStrength() && !e.attackerSprinting() && airborne.isCritical(e);
        }

        static CriticalRule never() { return e -> false; }

        static CriticalRule always() { return e -> true; }

        static void registerFactories() {
            FieldFns.register(CriticalRule.class, "vanilla", "1.8's crit on the client's on-ground flag", args -> vanilla());
            FieldFns.register(CriticalRule.class, "airborne(ground, fall?)", "1.8's crit with its own ground and fall checks",
                    args -> args.size() == 2 ? airborne(args.of(0, GroundCheck.class), args.of(1, FallCheck.class))
                            : airborne(args.arity(1).of(0, GroundCheck.class)));
            FieldFns.register(CriticalRule.class, "modern(fall?)", "26.x's crit: full charge, no sprint",
                    args -> args.size() == 0 ? modern() : modern(args.arity(1).of(0, FallCheck.class)));
            FieldFns.register(CriticalRule.class, "never", "no crits", args -> never());
            FieldFns.register(CriticalRule.class, "always", "every hit crits", args -> always());
        }
    }

    /** Applies the combat ruleset (damage, knockback, ...) to a detected hit. */
    @FunctionalInterface
    public interface AttackRule {

        /** Target may be null for swing/raytraced emulated attacks. */
        void processAttack(AttackEvent event);

        /** A stab action with a {@code piercing_weapon} in the main hand. */
        default void processStab(Player player) {}

        /** A {@code kinetic_weapon} use starting; the rule sets its use time to hold it. */
        default void startKinetic(PlayerUseItemEvent event) {}

        /** Each tick a {@code kinetic_weapon} is held in use. */
        default void kineticTick(Player player) {}

        @FunctionalInterface
        interface Ruleset {
            AttackRule create(Services services);
        }
    }

    @Override public @NotNull Entity getEntity() { return snapshot().attacker(); }
}
