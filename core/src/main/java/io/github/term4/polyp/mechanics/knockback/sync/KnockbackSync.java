package io.github.term4.polyp.mechanics.knockback.sync;

import io.github.term4.polyp.mechanics.knockback.KnockbackConfigResolver.KnockbackContext;
import io.github.term4.polyp.tracking.motion.MotionTracker;
import io.github.term4.polyp.util.tick.TickScaler;
import net.minestom.server.collision.Aerodynamics;
import net.minestom.server.coordinate.Vec;
import net.minestom.server.entity.Player;
import org.jetbrains.annotations.Nullable;

/**
 * Knockback sync: the victim's state as it will be when the knockback reaches its client, in place of the server's
 * current one. Only the ground state and motY the knockback folds change; the velocity still goes out at once.
 */
@FunctionalInterface
public interface KnockbackSync {

    /** The state the knockback reads instead (b/t), or null to keep the server's. */
    @Nullable Arrival predict(KnockbackContext ctx, Vec velocity, boolean onGround);

    record Arrival(boolean onGround, Vec velocity) {}

    /**
     * An airborne victim that {@code landing} puts on the ground within the {@code horizon} of its {@code latency} is
     * hit as grounded, resting motY. Otherwise its arc is stepped over the horizon when {@code advanceAirborne}.
     * Fluids, climbables, webs, flight and gliding are left alone.
     */
    static KnockbackSync predicted(Latency latency, Horizon horizon, Landing landing, boolean advanceAirborne) {
        return (ctx, velocity, onGround) -> {
            if (onGround || !(ctx.snap().target() instanceof Player victim)) return null;
            if (victim.isFlying() || victim.isFlyingWithElytra() || MotionTracker.inMedium(victim)) return null;
            double ms = latency.millis(victim);
            if (ms < 0) return null;
            Integer ticks = horizon.ticks(victim, ms);
            if (ticks == null) return null;
            Aerodynamics aero = victim.getAerodynamics();
            double g = TickScaler.gravityPerTick(victim, aero.gravity());
            double drag = TickScaler.dragPerTick(victim, aero.verticalAirResistance());
            if (landing.lands(victim, ticks)) return new Arrival(true, velocity.withY(-g * drag));
            if (!advanceAirborne) return null;
            double vy = velocity.y();
            for (int i = 0; i < ticks; i++) vy = (vy - g) * drag;
            return new Arrival(false, velocity.withY(vy));
        };
    }
}
