package io.github.term4.polyp.mechanics.damage.types.falling;

import net.minestom.server.instance.block.Block;

/** Snapshot {@code detail} for a block landing on a body: its fall, and for a stalactite the length it broke off with (else 0). */
public record FallingHit(Block block, float distance, int length) {

    /** The whole blocks that count, {@code ceil(distance - 1)}. */
    public int blocks() { return Math.max(0, (int) Math.ceil(distance - 1)); }
}
