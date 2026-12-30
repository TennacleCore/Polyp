package io.github.term4.polyp.mechanics.knockback.sync;

import io.github.term4.polyp.config.FieldFns;
import io.github.term4.polyp.tracking.motion.MotionTracker;
import net.minestom.server.entity.Player;
import org.jetbrains.annotations.Nullable;

/** Whether an airborne victim will have landed {@code ticks} server ticks on. */
@FunctionalInterface
public interface Landing {

    boolean lands(Player victim, int ticks);

    /**
     * The server's own arc ({@link MotionTracker#onGround(net.minestom.server.entity.Entity, int)}) lands within
     * {@code ticks}, and the ground is no further than {@code maxGap} below the feet; null = any gap.
     */
    static Landing arc(@Nullable Double maxGap) {
        return (victim, ticks) -> MotionTracker.onGround(victim, Math.max(1, ticks))
                && (maxGap == null || MotionTracker.groundWithin(victim, maxGap));
    }

    static void registerFactories() {
        FieldFns.register(Landing.class, "arc([maxGap])",
                "the server's arc lands within the horizon, ground at most maxGap below",
                args -> {
                    if (args.size() != 1) args.arity(0);
                    return arc(args.size() == 1 ? args.dbl(0) : null);
                });
    }
}
