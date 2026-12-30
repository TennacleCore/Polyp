package io.github.term4.polyp.tracking.motion;

import net.minestom.server.instance.block.Block;
import net.minestom.server.instance.block.BlockTags;
import net.minestom.server.registry.RegistryTag;

/** What a landing leaves of motY. A sneaking body never bounces. */
@FunctionalInterface
public interface BounceModel {

    /** {@code motY} is negative; {@code moved} is how much of it the floor let through; gravity and drag are per tick. */
    double land(Block floor, double motY, double moved, double gravity, double drag);

    /** Slime alone, at full speed. */
    BounceModel LEGACY = (floor, motY, moved, gravity, drag) -> floor.compare(Block.SLIME_BLOCK) ? -motY : 0;

    /** 26.4 {@code Entity.restituteMovementAfterCollisions}: slime 1, beds 0.75, and the part-step's gravity and drag given back. */
    BounceModel MODERN = new BounceModel() {
        private final RegistryTag<Block> beds = Block.staticRegistry().getTag(BlockTags.BEDS);

        @Override public double land(Block floor, double motY, double moved, double gravity, double drag) {
            if (-motY <= gravity) return 0;
            double restitution = floor.compare(Block.SLIME_BLOCK) ? 1.0F : beds != null && beds.contains(floor) ? 0.75F : 0;
            double part = moved / motY;
            return (part * gravity - motY) * (1 + part * (drag - 1)) * restitution;
        }
    };
}
