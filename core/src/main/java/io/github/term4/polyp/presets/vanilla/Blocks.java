package io.github.term4.polyp.presets.vanilla;

import io.github.term4.polyp.mechanics.blocks.BlocksConfig;

/** Modern blocks: the registered rules place them; a dig keeps the 0.7 finish rule 26.1 shares with 1.8. */
public final class Blocks {

    private Blocks() {}

    public static BlocksConfig config() {
        return BlocksConfig.builder()
                .chestPlacement(BlocksConfig.Placement.MODERN)
                .railPlacement(BlocksConfig.Placement.MODERN)
                .facingPlacement(BlocksConfig.Placement.MODERN)
                .attachPlacement(BlocksConfig.Placement.MODERN)
                .groundPlacement(BlocksConfig.Placement.MODERN)
                .digFinishShare(0.7)
                .digFinishLate(true)
                .build();
    }
}
