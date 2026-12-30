package io.github.term4.polyp.mechanics.blocks;

import io.github.term4.polyp.world.MechanicsWorld;
import net.minestom.server.coordinate.BlockVec;
import net.minestom.server.coordinate.Point;
import net.minestom.server.instance.block.Block;
import net.minestom.server.instance.block.BlockFace;
import net.minestom.server.instance.block.rule.BlockPlacementRule;
import net.minestom.server.instance.block.rule.BlockPlacementRule.PlacementState;
import net.minestom.server.instance.block.rule.BlockPlacementRule.UpdateState;
import net.minestom.server.utils.Direction;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.BiConsumer;

/**
 * 1.8's {@code BlockRailBase.Rail}: a new rail turns to the neighbors with an end to spare, never to the placer's look,
 * and turns them to itself. Power flips the curve of a junction of three, and a detector rail that turns has the
 * junctions beside it look again.
 */
final class LegacyRailPlacement implements LegacyPlacement {

    static boolean isRail(Block block) {
        return block.compare(Block.RAIL) || straightOnly(block);
    }

    private static boolean straightOnly(Block block) {
        return block.compare(Block.POWERED_RAIL) || block.compare(Block.DETECTOR_RAIL) || block.compare(Block.ACTIVATOR_RAIL);
    }

    @Override
    public boolean allows(Block.Getter world, Point at, BlockFace side, float yaw, Block placing) {
        return LegacySupport.top(world.getBlock(at.sub(0, 1, 0)));
    }

    @Override
    public Block place(PlacementState state, @Nullable BlockPlacementRule modern) {
        BlockVec at = state.placePosition().asBlockVec();
        Track track = new Track(loaded(state.instance()));
        track.lay(at, LegacyPlacement.waterlogged(state, state.block()));
        Block placed = track.laid.remove(at);
        settle(track.laid, ((Block.Setter) state.instance())::setBlock);
        return placed;
    }

    @Override
    public @Nullable Block update(UpdateState state, @Nullable BlockPlacementRule modern) {
        Block rail = state.currentBlock();
        BlockVec at = state.blockPosition().asBlockVec();
        if (!LegacySupport.top(state.instance().getBlock(at.sub(0, 1, 0)))) return null;
        Direction climb = Shape.of(rail).climb;
        if (climb != null && !LegacySupport.top(state.instance().getBlock(step(at, climb)))) return null;
        return rail;
    }

    static void sourceChanged(MechanicsWorld world, BlockVec source, Block previous, Block now) {
        if (SETTLING.get()) return;
        Map<BlockVec, Block> turned = turned(loaded(world), LegacyPower.told(source, previous, now));
        if (!turned.isEmpty()) settle(turned, world::setBlock);
    }

    /** What the rails at {@code told} turn, themselves and others. */
    static Map<BlockVec, Block> turned(Block.Getter world, Collection<BlockVec> told) {
        Track track = new Track(world);
        told.forEach(track::tell);
        return track.laid;
    }

    // the track has already told every rail these turn
    private static final ThreadLocal<Boolean> SETTLING = ThreadLocal.withInitial(() -> false);

    private static void settle(Map<BlockVec, Block> laid, BiConsumer<BlockVec, Block> set) {
        SETTLING.set(true);
        try {
            laid.forEach(set);
        } finally {
            SETTLING.set(false);
        }
    }

    private static Block.Getter loaded(Block.Getter view) {
        MechanicsWorld world = MechanicsWorld.ofView(view);
        if (world == null) return view;
        return (x, y, z, condition) -> world.isChunkLoaded(x >> 4, z >> 4) ? view.getBlock(x, y, z, condition) : Block.AIR;
    }

    private static BlockVec step(BlockVec at, Direction side) {
        return at.add(side.normalX(), 0, side.normalZ());
    }

    private enum Shape {
        NORTH_SOUTH(Direction.NORTH, Direction.SOUTH, null),
        EAST_WEST(Direction.WEST, Direction.EAST, null),
        ASCENDING_EAST(Direction.WEST, Direction.EAST, Direction.EAST),
        ASCENDING_WEST(Direction.WEST, Direction.EAST, Direction.WEST),
        ASCENDING_NORTH(Direction.NORTH, Direction.SOUTH, Direction.NORTH),
        ASCENDING_SOUTH(Direction.NORTH, Direction.SOUTH, Direction.SOUTH),
        SOUTH_EAST(Direction.EAST, Direction.SOUTH, null),
        SOUTH_WEST(Direction.WEST, Direction.SOUTH, null),
        NORTH_WEST(Direction.WEST, Direction.NORTH, null),
        NORTH_EAST(Direction.EAST, Direction.NORTH, null);

        final List<Direction> ends;
        final @Nullable Direction climb;

        Shape(Direction one, Direction other, @Nullable Direction climb) {
            this.ends = List.of(one, other);
            this.climb = climb;
        }

        static Shape of(Block rail) {
            return valueOf(rail.getProperty("shape").toUpperCase(Locale.ROOT));
        }

        Block on(Block rail) { return rail.withProperty("shape", name().toLowerCase(Locale.ROOT)); }
    }

    /** The world with the rails laid so far on top, each told in 1.8's order. */
    private static final class Track {

        final Map<BlockVec, Block> laid = new HashMap<>();
        private final Block.Getter world;

        Track(Block.Getter world) { this.world = world; }

        void lay(BlockVec at, Block rail) {
            laid.put(at, Shape.NORTH_SOUTH.on(rail));
            relay(at, true);
        }

        void tell(BlockVec at) {
            if (get(at).compare(Block.RAIL) && neighbors(at) == 3) relay(at, false);
        }

        private boolean turn(BlockVec at, Block rail) {
            if (get(at).equals(rail)) return false;
            laid.put(at, rail);
            if (rail.compare(Block.DETECTOR_RAIL)) for (Direction side : LegacyPower.TOLD) tell(LegacyPower.step(at, side));
            return true;
        }

        private void relay(BlockVec at, boolean placing) {
            Block rail = get(at);
            boolean powered = LegacyPower.at(this::get, at);
            boolean north = spare(at, Direction.NORTH), south = spare(at, Direction.SOUTH), west = spare(at, Direction.WEST), east = spare(at, Direction.EAST);
            if (powered && north && south) south = false;
            if (powered && west && east && (north || south)) east = false;
            Shape shape = shape(at, rail, north, south, west, east);
            if (!turn(at, shape.on(rail)) && !placing) return;
            for (BlockVec end : ends(at, shape)) {
                BlockVec neighbor = rail(end);
                if (neighbor == null) continue;
                List<BlockVec> joined = joined(neighbor);
                if (joined.size() == 2 && !reaches(joined, at)) continue;
                joined.add(at);
                Block theirs = get(neighbor);
                turn(neighbor, shape(neighbor, theirs, reaches(joined, step(neighbor, Direction.NORTH)), reaches(joined, step(neighbor, Direction.SOUTH)),
                        reaches(joined, step(neighbor, Direction.WEST)), reaches(joined, step(neighbor, Direction.EAST))).on(theirs));
            }
        }

        int neighbors(BlockVec at) {
            int count = 0;
            for (Direction side : Direction.HORIZONTAL) if (rail(step(at, side)) != null) count++;
            return count;
        }

        private boolean spare(BlockVec at, Direction side) {
            BlockVec neighbor = rail(step(at, side));
            if (neighbor == null) return false;
            List<BlockVec> joined = joined(neighbor);
            return joined.size() != 2 || reaches(joined, at);
        }

        // a junction takes the south curve before the north one, and the east before the west
        private Shape shape(BlockVec at, Block rail, boolean north, boolean south, boolean west, boolean east) {
            if ((north || south) && (west || east) && !straightOnly(rail)) {
                if (south) return east ? Shape.SOUTH_EAST : Shape.SOUTH_WEST;
                return east ? Shape.NORTH_EAST : Shape.NORTH_WEST;
            }
            if (west || east) {
                if (climbs(at, Direction.WEST)) return Shape.ASCENDING_WEST;
                return climbs(at, Direction.EAST) ? Shape.ASCENDING_EAST : Shape.EAST_WEST;
            }
            if (!north && !south) return Shape.NORTH_SOUTH;
            if (climbs(at, Direction.SOUTH)) return Shape.ASCENDING_SOUTH;
            return climbs(at, Direction.NORTH) ? Shape.ASCENDING_NORTH : Shape.NORTH_SOUTH;
        }

        private boolean climbs(BlockVec at, Direction side) {
            return isRail(get(step(at, side).add(0, 1, 0)));
        }

        /** The rails at {@code at}'s ends that point back at it. */
        private List<BlockVec> joined(BlockVec at) {
            List<BlockVec> joined = new ArrayList<>();
            for (BlockVec end : ends(at, Shape.of(get(at)))) {
                BlockVec neighbor = rail(end);
                if (neighbor != null && reaches(ends(neighbor, Shape.of(get(neighbor))), at)) joined.add(neighbor);
            }
            return joined;
        }

        private static List<BlockVec> ends(BlockVec at, Shape shape) {
            List<BlockVec> ends = new ArrayList<>();
            for (Direction side : shape.ends) ends.add(step(at, side).add(0, side == shape.climb ? 1 : 0, 0));
            return ends;
        }

        private static boolean reaches(List<BlockVec> ends, BlockVec column) {
            for (BlockVec end : ends) if (end.blockX() == column.blockX() && end.blockZ() == column.blockZ()) return true;
            return false;
        }

        /** The rail level with {@code at}, else one above, else one below. */
        private @Nullable BlockVec rail(BlockVec at) {
            for (int dy : new int[]{0, 1, -1}) {
                BlockVec here = at.add(0, dy, 0);
                if (isRail(get(here))) return here;
            }
            return null;
        }

        private Block get(int x, int y, int z, Block.Getter.Condition condition) { return get(new BlockVec(x, y, z)); }

        private Block get(BlockVec at) {
            Block rail = laid.get(at);
            return rail != null ? rail : world.getBlock(at);
        }
    }
}
