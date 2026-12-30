package io.github.term4.polyp.presets.vanilla18;

import io.github.term4.polyp.mechanics.blocks.BlocksConfig;
import io.github.term4.polyp.vri.BlockDrops;

/**
 * 1.8 blocks: placed as 1.8 places them; a dig finished short of 70% waits for the server's own count.
 */
public final class Blocks {

    private Blocks() {}

    public static BlocksConfig config() {
        return BlocksConfig.builder()
                .chestPlacement(BlocksConfig.Placement.LEGACY)
                .railPlacement(BlocksConfig.Placement.LEGACY)
                .facingPlacement(BlocksConfig.Placement.LEGACY)
                .attachPlacement(BlocksConfig.Placement.LEGACY)
                .groundPlacement(BlocksConfig.Placement.LEGACY)
                .falls(BlockDrops.SELF)
                .digFinishShare(0.7)
                .digFinishLate(true)
                .build();
    }
}
