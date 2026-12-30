package io.github.term4.polyp.mechanics.blocks;

import io.github.term4.polyp.util.BlockContact;
import net.minestom.server.instance.block.Block;

import java.util.Set;

/** What a 1.8 block can hold. */
final class LegacySupport {

    // whole cubes of a see-through Material: 1.8 hangs and stands nothing on them
    private static final Set<String> CLEAR = Set.of("glowstone", "sea_lantern", "tnt", "ice", "frosted_ice");

    private LegacySupport() {}

    static String name(Block block) { return block.key().value(); }

    /** {@code isFullCube}: by the model, so soul sand and an end portal frame are, a drawn-in piston is not. */
    static boolean whole(Block block) {
        if (block.compare(Block.SOUL_SAND) || block.compare(Block.END_PORTAL_FRAME)) return true;
        if (block.compare(Block.PISTON) || block.compare(Block.STICKY_PISTON) || block.compare(Block.BEACON)) return false;
        return BlockContact.isFullCube(block);
    }

    /** {@code World.isBlockNormalCube}. */
    static boolean cube(Block block) {
        String name = name(block);
        return !CLEAR.contains(name) && !name.endsWith("glass") && !name.endsWith("_leaves") && !name.endsWith("_grate") && whole(block);
    }

    /** {@code Block.isNormalCube}: that, and no source of power. */
    static boolean unpoweredCube(Block block) {
        return !block.compare(Block.REDSTONE_BLOCK) && cube(block);
    }

    /** {@code World.doesBlockHaveSolidTopSurface}. */
    static boolean top(Block block) {
        String name = name(block);
        if (name.endsWith("_stairs")) return "top".equals(block.getProperty("half"));
        if (name.endsWith("_slab")) return !"bottom".equals(block.getProperty("type"));
        // seven layers, not the full eight: 1.8 compares the wrong number
        if (block.compare(Block.SNOW)) return "7".equals(block.getProperty("layers"));
        return block.compare(Block.HOPPER) || cube(block);
    }
}
