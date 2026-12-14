package io.github.term4.polyp.mechanics.attack;

import io.github.term4.polyp.config.FieldFns;
import io.github.term4.polyp.tracking.motion.MotionTracker;
import net.minestom.server.entity.Entity;
import org.jetbrains.annotations.NotNull;

/**
 * Refuses a crit the {@link io.github.term4.polyp.api.event.attack.AttackEvent.CriticalRule} allowed, from how the
 * attacker is falling into the ground. Set on {@link AttackConfig#critGate}; a server can supply its own.
 */
@FunctionalInterface
public interface CritGate {

    /** The attacker's fall at the hit. */
    interface Fall {
        @NotNull Entity attacker();

        /** The last move's drop; 0 rising or level. */
        double lastFall();

        /** The attacker's box, dropped {@code depth}, meets the ground. A collision sweep. */
        boolean groundWithin(double depth);

        static @NotNull Fall of(@NotNull Entity attacker) {
            double dy = MotionTracker.positionDelta(attacker).y();
            return new Fall() {
                @Override public @NotNull Entity attacker() { return attacker; }
                @Override public double lastFall() { return Math.max(0, -dy); }
                @Override public boolean groundWithin(double depth) { return MotionTracker.groundWithin(attacker, depth); }
            };
        }
    }

    boolean refuses(@NotNull Fall fall);

    CritGate NONE = fall -> false;

    /** Ground within {@code scale × lastFall + margin}. Hypixel: {@code step(1, 0)}. */
    static @NotNull CritGate step(double scale, double margin) {
        return fall -> {
            double depth = scale * fall.lastFall() + margin;
            return depth > 0 && fall.groundWithin(depth);
        };
    }

    /** Ground within a fixed {@code blocks}. */
    static @NotNull CritGate height(double blocks) {
        return step(0, blocks);
    }

    static @NotNull CritGate any(@NotNull CritGate... gates) {
        return fall -> {
            for (CritGate g : gates) if (g.refuses(fall)) return true;
            return false;
        };
    }

    static void registerFactories() {
        FieldFns.register(CritGate.class, "none", "no crit refused", args -> NONE);
        FieldFns.register(CritGate.class, "step(scale, margin)", "ground within scale x the last move's fall + margin",
                args -> step(args.arity(2).dbl(0), args.dbl(1)));
        FieldFns.register(CritGate.class, "height(blocks)", "ground within a fixed height",
                args -> height(args.arity(1).dbl(0)));
        FieldFns.register(CritGate.class, "any(gates...)", "refused when any gate refuses", args -> {
            CritGate[] gates = new CritGate[args.size()];
            for (int i = 0; i < gates.length; i++) gates[i] = args.of(i, CritGate.class);
            return any(gates);
        });
    }
}
