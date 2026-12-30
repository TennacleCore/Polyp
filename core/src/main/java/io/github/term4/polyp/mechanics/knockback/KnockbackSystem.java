package io.github.term4.polyp.mechanics.knockback;

import io.github.term4.polyp.platform.player.PolypPlayer;
import io.github.term4.polyp.MechanicsProfiles;
import io.github.term4.polyp.tracking.motion.VelocityContext;
import io.github.term4.polyp.MechanicsKeys;
import io.github.term4.polyp.ScopedSystem;
import io.github.term4.polyp.Polyp;
import io.github.term4.polyp.Services;
import io.github.term4.polyp.api.event.knockback.KnockbackEvent;
import io.github.term4.polyp.api.event.knockback.PreKnockbackEvent;
import io.github.term4.polyp.api.event.knockback.KnockbackAppliedEvent;
import io.github.term4.polyp.platform.compatibility.LegacyVelocityBridge;
import io.github.term4.polyp.tracking.motion.LegacyVelocity;
import io.github.term4.polyp.tracking.motion.MotionTracker;
import io.github.term4.polyp.tracking.motion.VelocityRule;
import net.kyori.adventure.key.Key;
import net.minestom.server.property.ServerProperties;
import net.minestom.server.coordinate.Vec;
import net.minestom.server.entity.Entity;
import net.minestom.server.entity.Player;
import io.github.term4.polyp.util.tick.TickContext;
import io.github.term4.polyp.util.tick.TickPhase;
import io.github.term4.polyp.util.tick.TickSystem;
import net.minestom.server.event.Event;
import net.minestom.server.event.EventDispatcher;
import net.minestom.server.event.EventNode;
import net.minestom.server.event.ListenerHandle;
import net.minestom.server.tag.Tag;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Knockback system, configured via {@link KnockbackConfig} or the {@link KnockbackEvent} API. No invul window of its
 * own (neither does vanilla); every {@link #apply} deals knockback and gating lives in the attack processor.
 */
public final class KnockbackSystem extends ScopedSystem<KnockbackConfig> {

    /** This system's identity for per-module TPS scaling (its {@code referenceTps} feel-baseline). */
    public static final Key KEY = Key.key("polyp:knockback");

    private final KnockbackCalculator calc;
    private final MechanicsProfiles profiles;
    private final Services services;
    private final EventNode<@NotNull Event> node;

    // Pre/Applied fire only when listened to; main always fires
    private static final ListenerHandle<PreKnockbackEvent> PRE_KNOCKBACK = EventDispatcher.getHandle(PreKnockbackEvent.class);
    private static final ListenerHandle<KnockbackAppliedEvent> KNOCKBACK_APPLIED = EventDispatcher.getHandle(KnockbackAppliedEvent.class);

    public KnockbackSystem(Polyp polyp, KnockbackConfig config) {
        super(polyp, MechanicsKeys.KNOCKBACK, config);
        this.profiles = polyp.profiles();
        this.node = EventNode.all("polyp:knockback");
        this.services = polyp.services();
        this.calc = new KnockbackCalculator(this.services);
        if (HELD_HOOK.compareAndSet(false, true)) {
            TickSystem.register(TickPhase.DEFAULT, KnockbackSystem::sendHeld);
            TickSystem.onClockChange(e -> e.removeTag(HELD));
        }
    }

    /** Resolves the effective knockback values for {@code snap} (config chain + calculator defaults); the {@link KnockbackEvent} preview. */
    public KnockbackConfigResolver.ResolvedKnockbackConfig resolveConfig(KnockbackSnapshot snap) {
        return calc.resolveConfig(snap.config() != null ? snap : snap.withConfig(configFor(snap.target())));
    }

    public void apply(KnockbackSnapshot snap) {
        apply(snap, null);
    }

    private static final Tag<Pull> PULL = Tag.Transient("polyp:pull");
    private record Pull(Vec push, long tick) {}

    /** Knockback this tick's next hit folds in first, with no packet of its own (vanilla {@code blockedByItem}). {@code push} in b/t. */
    public void pullFirst(Entity target, Vec push) {
        target.setTag(PULL, new Pull(push, target.getAliveTicks()));
    }

    // LivingEntity.knockback on the motion the hit's own knockback then folds
    static Vec foldPull(Entity target, Vec vel, boolean onGround) {
        Pull pull = target.getTag(PULL);
        if (pull == null) return vel;
        target.removeTag(PULL);
        if (pull.tick() != target.getAliveTicks()) return vel;
        Vec p = pull.push();
        double y = onGround ? Math.min(0.4, vel.y() / 2 + p.length()) : vel.y();
        return new Vec(vel.x() / 2 - p.x(), y, vel.z() / 2 - p.z());
    }

    /**
     * Applies knockback plus an optional {@code impulse} stacked onto the computed velocity right before delivery -
     * un-folded (past the friction term), so it adds on top rather than being halved. Explosions use it to put the
     * falloff push on top of the base knockback; the impulse rides the same quantize + wire + applied event as the base.
     */
    public void apply(KnockbackSnapshot snap, @Nullable Vec impulse) {
        // an impulse is delivered regardless
        if (impulse == null && snap.config() == null && configFor(snap.target()) == null) return;

        if (PRE_KNOCKBACK.hasListener()) {
            PreKnockbackEvent pre = new PreKnockbackEvent(snap, services);
            EventDispatcher.call(pre);
            if (pre.isCancelled()) return;
            snap = pre.finalSnap();
        }

        var event = new KnockbackEvent(snap, services);
        EventDispatcher.call(event);
        if (event.isCancelled()) return;
        KnockbackSnapshot finalSnap = event.finalSnap();

        Entity target = finalSnap.target();
        if (target == null) return;
        KnockbackSnapshot cfgSnap = finalSnap.config() != null ? finalSnap : finalSnap.withConfig(configFor(target));

        // an override skips compute, so the quantize knobs are resolved lazily below
        @Nullable Vec velocity;
        @Nullable KnockbackConfigResolver.ResolvedKnockbackConfig resolved;
        if (event.velocity() != null) {
            velocity = event.velocity();
            resolved = null;
        } else {
            KnockbackCalculator.KnockbackResult result = calc.computeResult(cfgSnap);
            velocity = result != null ? result.velocity() : null;
            resolved = result != null ? result.config() : null;
            if (velocity != null && event.direction() != null) {
                double mag = Math.sqrt(velocity.x() * velocity.x() + velocity.z() * velocity.z());
                Vec dir = event.direction().normalize();
                velocity = new Vec(dir.x() * mag, velocity.y(), dir.z() * mag);
            }
        }

        if (impulse != null) velocity = velocity != null ? velocity.add(impulse) : impulse;

        if (velocity != null) {
            if (resolved == null) resolved = calc.resolveConfig(cfgSnap);
            int delay = event.sendDelay() != null ? event.sendDelay() : resolved.sendDelay().ticks(context(cfgSnap));
            broadcast(target, velocity, resolved, finalSnap, delay);
            // EntityLiving.a, the knockback a hit with a source gets, sets isAirBorne: tracked this tick
            if (finalSnap.source() != null && target instanceof PolypPlayer player) player.relayImpulse();
        }
    }

    /**
     * Puts a pre-computed velocity straight on the wire (quantize + the 1.8-exact ViaBridge) with NO calculation or
     * velocity fold - the explosion uses it for the radial (Hypixel) knockback, which SETS the victim's velocity to
     * {@code push + base} rather than folding the pre-hit velocity like the vanilla {@code a()} path.
     */
    public void deliver(@NotNull Entity target, @NotNull Vec velocity) {
        KnockbackSnapshot snap = new KnockbackSnapshot(target, false, null, null, null, null);
        broadcast(target, velocity, resolveConfig(snap), snap, 0);
    }

    private KnockbackConfigResolver.KnockbackContext context(KnockbackSnapshot snap) {
        return KnockbackConfigResolver.KnockbackContext.of(snap, services);
    }

    private static final Tag<Held> HELD = Tag.Transient("polyp:held-velocity");
    private record Held(KnockbackSystem system, long due, KnockbackSnapshot snap, KnockbackConfigResolver.ResolvedKnockbackConfig resolved) {}
    private static final AtomicBoolean HELD_HOOK = new AtomicBoolean();

    private void broadcast(Entity target, Vec velocity, KnockbackConfigResolver.ResolvedKnockbackConfig resolved,
                           KnockbackSnapshot snap, int delay) {
        double tps = ServerProperties.SERVER_TICKS_PER_SECOND.get();
        velocity = wired(target, velocity, resolved, tps);
        boolean held = delay > 0 && target instanceof Player;
        // non-melee stays in server mot and folds into later hits; melee restores (measured, see foldDelivered).
        // a held send is a tracker send: it reads server mot, so melee folds too
        if (!snap.melee() || held) MotionTracker.foldDelivered(target, velocity.div(tps));
        if (held) {
            Held old = target.getTag(HELD);
            long due = TickSystem.tick(target) + delay;
            target.setTag(HELD, new Held(this, old != null ? Math.min(old.due(), due) : due, snap, resolved));
            return;
        }
        // Player.attack's own send clears hurtMarked: the pending tracker send never goes
        target.removeTag(HELD);
        send(target, velocity, resolved, snap, snap.melee() && !resolved.meleeVelocityToViewers());
    }

    private static void sendHeld(TickContext ctx) {
        double tps = ServerProperties.SERVER_TICKS_PER_SECOND.get();
        for (Player p : ctx.world().players()) {
            if (!ctx.owns(p)) continue;
            Held h = p.getTag(HELD);
            if (h == null || ctx.tick() < h.due()) continue;
            p.removeTag(HELD);
            KnockbackSystem sys = h.system();
            sys.send(p, sys.wired(p, MotionTracker.trackedMotion(p).mul(tps), h.resolved(), tps), h.resolved(), h.snap(), false);
        }
    }

    private Vec wired(Entity target, Vec velocity, KnockbackConfigResolver.ResolvedKnockbackConfig resolved, double tps) {
        KnockbackConfig.WireRule wire = resolved.wireRule();
        if (wire == null) {
            // scope-only, NOT the effectiveVelocity chain: the floor is the victim network's tracker law, so a
            // config-pinned estimate rule must not shadow it
            VelocityRule rule = profiles.resolve(target, MechanicsKeys.VELOCITY);
            VelocityContext vctx = VelocityContext.of(target);
            if (VelocityRule.wireFloored(rule, vctx)) wire = bt -> VelocityRule.wireFloor(rule, vctx, bt);
        }
        // before the fold: the tracker must see what the client will receive
        return wire != null ? wire.apply(velocity.div(tps)).mul(tps) : velocity;
    }

    private void send(Entity target, Vec raw, KnockbackConfigResolver.ResolvedKnockbackConfig resolved,
                      KnockbackSnapshot snap, boolean selfOnly) {
        boolean quantize = resolved.quantizeVelocity();
        double cap = resolved.velocityCap();
        Vec applied = quantize ? LegacyVelocity.snap(raw, cap) : raw;
        Runnable send = () -> {
            // exact 1.8 wire for a knocked legacy client above the LP-exact band (via ViaBridge); else the normal LP broadcast
            if (!(quantize && LegacyVelocityBridge.applyExact(target, raw, applied, cap))) target.setVelocity(applied);
        };
        if (selfOnly && target instanceof PolypPlayer player) {
            player.velocityToSelfOnly(send);
        } else {
            send.run();
        }
        if (KNOCKBACK_APPLIED.hasListener()) EventDispatcher.call(new KnockbackAppliedEvent(snap, applied, services));
    }

    public EventNode<@NotNull Event> node() { return node; }

    /** Installs inert (no install-level config): an {@link #apply} with no scoped or snapshot config applies nothing. */
    public static KnockbackSystem install(Polyp polyp) {
        return install(polyp, (KnockbackConfig) null);
    }

    public static KnockbackSystem install(Polyp polyp, KnockbackConfig config) {
        return polyp.installModule(new KnockbackSystem(polyp, config));
    }

}