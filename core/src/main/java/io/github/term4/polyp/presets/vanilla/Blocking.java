package io.github.term4.polyp.presets.vanilla;

import io.github.term4.polyp.mechanics.blocking.BlockingBehavior;
import io.github.term4.polyp.mechanics.blocking.BlockingConfig;
import io.github.term4.polyp.mechanics.blocking.BlockingTypeConfig;
import net.minestom.server.item.Material;

/** 26.4 shields: the item's {@code blocks_attacks} component, and a whole block ends the hit. */
public final class Blocking {

    private Blocking() {}

    public static BlockingConfig config() {
        return BlockingConfig.builder()
                .defaults(BlockingTypeConfig.builder()
                        .behavior(BlockingBehavior.COMPONENT)
                        .fullBlockLands(false)
                        .blocksZeroDamage(true)
                        .partialBlockPush(0.5)
                        .build())
                .materials(Material.SHIELD)
                .build();
    }
}
