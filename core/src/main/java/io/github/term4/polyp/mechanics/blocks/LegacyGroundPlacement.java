package io.github.term4.polyp.mechanics.blocks;

import net.minestom.server.coordinate.Point;
import net.minestom.server.instance.block.Block;
import net.minestom.server.instance.block.BlockFace;
import net.minestom.server.instance.block.rule.BlockPlacementRule;
import net.minestom.server.instance.block.rule.BlockPlacementRule.PlacementState;
import net.minestom.server.utils.Direction;
import org.jetbrains.annotations.Nullable;

import java.util.Locale;

/**
 * Beds, trapdoors, fence gates and pumpkins, which 1.8 will not put in the air. Nothing falls later: in 1.8 a trapdoor
 * did, but maps hang them freely.
 */
final class LegacyGroundPlacement implements LegacyPlacement {

    static boolean has(String name) {
        return name.endsWith("_bed") || name.endsWith("_trapdoor") || name.endsWith("_fence_gate")
                || name.equals("pumpkin") || name.equals("carved_pumpkin") || name.equals("jack_o_lantern");
    }

    @Override
    public boolean allows(Block.Getter world, Point at, BlockFace side, float yaw, Block placing) {
        Block below = world.getBlock(at.sub(0, 1, 0));
        String name = LegacySupport.name(placing);
        if (name.endsWith("_bed")) {
            Direction head = LegacyChestPlacement.horizontal(yaw);
            return side == BlockFace.TOP && LegacySupport.top(below) && LegacySupport.top(world.getBlock(at.add(head.normalX(), -1, head.normalZ())));
        }
        if (name.endsWith("_trapdoor")) return side.toDirection().horizontal() && holdsTrapdoor(world.getBlock(at.relative(side.getOppositeFace())));
        return name.endsWith("_fence_gate") ? below.solid() : LegacySupport.top(below);
    }

    private static boolean holdsTrapdoor(Block block) {
        String name = LegacySupport.name(block);
        return name.endsWith("_slab") || name.endsWith("_stairs") || block.compare(Block.GLOWSTONE) || LegacySupport.cube(block);
    }

    @Override
    public @Nullable Block place(PlacementState state, @Nullable BlockPlacementRule modern) {
        Block placed = LegacyPlacement.modern(state, modern);
        if (placed == null || !LegacySupport.name(placed).endsWith("_trapdoor") || state.blockFace() == null) return placed;
        boolean top = state.cursorPosition() != null && state.cursorPosition().y() > 0.5;
        return placed.withProperty("facing", state.blockFace().name().toLowerCase(Locale.ROOT)).withProperty("half", top ? "top" : "bottom");
    }
}
