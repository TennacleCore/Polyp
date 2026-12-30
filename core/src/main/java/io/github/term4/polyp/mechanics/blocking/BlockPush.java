package io.github.term4.polyp.mechanics.blocking;

import io.github.term4.polyp.Services;
import io.github.term4.polyp.config.FieldFns;
import io.github.term4.polyp.mechanics.knockback.KnockbackSystem;
import io.github.term4.polyp.tracking.motion.MotionTracker;
import net.minestom.server.coordinate.Vec;
import net.minestom.server.entity.Player;

/** Where a block's push toward the attacker goes. {@code push} points from the attacker to the defender (b/t). */
@FunctionalInterface
public interface BlockPush {

    void apply(Player defender, Vec push, Services services);

    /** 26.x: folded into the same tick's hit knockback, no packet of its own; lost when the block ends the hit. */
    BlockPush HIT = (defender, push, services) -> {
        KnockbackSystem knockback = services.knockback();
        if (knockback != null) knockback.pullFirst(defender, push);
    };

    /** Into the defender's server-tracked motion, where later hits fold it; see {@link MotionTracker#knock}. MineMen 1.21: {@code motion(1, 5)}. */
    static BlockPush motion(int delayTicks, int airGraceTicks) {
        return (defender, push, services) -> MotionTracker.knock(defender, push, delayTicks, airGraceTicks);
    }

    static void registerFactories() {
        FieldFns.register(BlockPush.class, "hit", "folded into the same tick's hit knockback (26.x)", args -> HIT);
        FieldFns.register(BlockPush.class, "motion(delayTicks, airGraceTicks)",
                "into the defender's tracked motion, later hits fold it",
                args -> motion(args.arity(2).integer(0), args.integer(1)));
    }
}
