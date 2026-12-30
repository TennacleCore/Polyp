package io.github.term4.polyp.mechanics.blocks;

import net.minestom.server.coordinate.Point;
import net.minestom.server.coordinate.Pos;
import net.minestom.server.instance.block.Block;
import net.minestom.server.instance.block.BlockFace;
import net.minestom.server.instance.block.rule.BlockPlacementRule;
import net.minestom.server.instance.block.rule.BlockPlacementRule.PlacementState;
import net.minestom.server.utils.Direction;
import org.jetbrains.annotations.Nullable;

import java.util.Locale;

/** Pistons, dispensers and droppers: 1.8's {@code BlockPistonBase.getFacingFromEntity} never reads the pitch. */
final class LegacyFacingPlacement implements LegacyPlacement {

    private static final double EYES = 1.62, SNEAKING_EYES = 1.54;

    @Override
    public boolean allows(Block.Getter world, Point at, BlockFace side, float yaw, Block placing) { return true; }

    @Override
    public @Nullable Block place(PlacementState state, @Nullable BlockPlacementRule modern) {
        Block placed = LegacyPlacement.modern(state, modern);
        Pos player = state.playerPosition();
        if (placed == null || player == null) return placed;
        Direction facing = facing(player, state.isPlayerShifting() ? SNEAKING_EYES : EYES, state.placePosition());
        return placed.withProperty("facing", facing.name().toLowerCase(Locale.ROOT));
    }

    // distances run to the block's corner, not its middle
    static Direction facing(Pos player, double eyes, Point at) {
        if (Math.abs((float) player.x() - at.blockX()) < 2 && Math.abs((float) player.z() - at.blockZ()) < 2) {
            double above = player.y() + eyes - at.blockY();
            if (above > 2) return Direction.UP;
            if (above < 0) return Direction.DOWN;
        }
        return LegacyChestPlacement.horizontal(player.yaw()).opposite();
    }
}
