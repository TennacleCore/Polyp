package io.github.term4.polyp.tracking.motion;

import io.github.term4.polyp.config.FieldFns;
import net.minestom.server.entity.Entity;
import org.jetbrains.annotations.NotNull;

/** Which descent counts as vanilla's {@code fallDistance > 0}. */
@FunctionalInterface
public interface FallCheck {

    boolean fallen(@NotNull Entity entity);

    /** Down since last on the ground: the client's own count, and a 1.8 server's. */
    FallCheck SINCE_GROUND = MotionTracker::fallen;

    /**
     * Down since the last rising move packet as well: a 26.x server zeroes its count on any rise, so a player lifted
     * mid-fall loses the crit their client still shows until they descend again.
     */
    FallCheck SINCE_RISE = MotionTracker::fallenSinceRise;

    static void registerFactories() {
        FieldFns.register(FallCheck.class, "since-ground", "down since last on the ground, as the client counts",
                args -> SINCE_GROUND);
        FieldFns.register(FallCheck.class, "since-rise", "down since the last ground or rising move, as a 26.x server counts",
                args -> SINCE_RISE);
    }
}
