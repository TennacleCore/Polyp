package io.github.term4.polyp.tracking.motion;

import io.github.term4.polyp.config.FieldFns;
import net.minestom.server.entity.Entity;
import org.jetbrains.annotations.NotNull;

/** How an entity counts as on the ground. */
@FunctionalInterface
public interface GroundCheck {

    boolean grounded(@NotNull Entity entity);

    /** The move packet's flag, as a 1.8 server reads it. */
    GroundCheck CLIENT = Entity::isOnGround;

    /** {@link MotionTracker#onGround(Entity, int)}: the flag, or the server's arc lands within {@code ticks}. */
    static @NotNull GroundCheck ahead(int ticks) {
        return entity -> MotionTracker.onGround(entity, ticks);
    }

    /** The flag, or the box dropped {@code scale × the last move's fall + margin} meets the ground. Hypixel's crits: {@code step(1, 0)}. */
    static @NotNull GroundCheck step(double scale, double margin) {
        return entity -> {
            if (entity.isOnGround()) return true;
            double depth = scale * MotionTracker.lastFall(entity) + margin;
            return depth > 0 && MotionTracker.groundWithin(entity, depth);
        };
    }

    static void registerFactories() {
        FieldFns.register(GroundCheck.class, "client", "the move packet's on-ground flag", args -> CLIENT);
        FieldFns.register(GroundCheck.class, "ahead(ticks)", "the flag, or the server's arc lands within ticks",
                args -> ahead(args.arity(1).integer(0)));
        FieldFns.register(GroundCheck.class, "step(scale, margin)", "the flag, or ground within scale x the last move's fall + margin",
                args -> step(args.arity(2).dbl(0), args.dbl(1)));
    }
}
