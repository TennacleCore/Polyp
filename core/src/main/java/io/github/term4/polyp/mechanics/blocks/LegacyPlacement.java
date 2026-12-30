package io.github.term4.polyp.mechanics.blocks;

import net.minestom.server.coordinate.Point;
import net.minestom.server.instance.block.Block;
import net.minestom.server.instance.block.BlockFace;
import net.minestom.server.instance.block.rule.BlockPlacementRule;
import net.minestom.server.instance.block.rule.BlockPlacementRule.PlacementState;
import net.minestom.server.instance.block.rule.BlockPlacementRule.UpdateState;
import org.jetbrains.annotations.Nullable;

/** How 1.8 places one family of blocks. */
interface LegacyPlacement {

    boolean allows(Block.Getter world, Point at, BlockFace side, float yaw, Block placing);

    /** Runs only where {@link #allows} said yes. */
    @Nullable Block place(PlacementState state, @Nullable BlockPlacementRule modern);

    /** Null once nothing holds it. */
    default @Nullable Block update(UpdateState state, @Nullable BlockPlacementRule modern) {
        return modern != null ? modern.blockUpdate(state) : state.currentBlock();
    }

    static @Nullable Block modern(PlacementState state, @Nullable BlockPlacementRule modern) {
        return modern != null ? modern.blockPlace(state) : state.block();
    }

    static float yaw(PlacementState state) {
        return state.playerPosition() != null ? state.playerPosition().yaw() : 0f;
    }

    static Block waterlogged(PlacementState state, Block placed) {
        if (placed.getProperty("waterlogged") == null) return placed;
        Block there = state.instance().getBlock(state.placePosition());
        return placed.withProperty("waterlogged", String.valueOf(there.compare(Block.WATER) && "0".equals(there.getProperty("level"))));
    }
}
