package io.github.term4.polyp.mechanics.blocks;

import net.minestom.server.coordinate.BlockVec;
import net.minestom.server.instance.block.Block;
import net.minestom.server.utils.Direction;

import java.util.BitSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/** {@code World.isBlockPowered}, read off the blocks as they stand. Nothing here runs a circuit. */
final class LegacyPower {

    private LegacyPower() {}

    static boolean at(Block.Getter world, BlockVec at) {
        for (Direction side : Direction.values()) {
            BlockVec next = step(at, side);
            if (LegacySupport.unpoweredCube(world.getBlock(next)) ? through(world, next) : weak(world, next, side)) return true;
        }
        return false;
    }

    private static final BitSet SOURCES = new BitSet();
    static {
        for (Block block : Block.values()) if (provides(block)) for (Block state : block.possibleStates()) SOURCES.set(state.stateId());
    }

    static boolean source(Block block) { return source(block.stateId()); }

    static boolean source(int stateId) { return SOURCES.get(stateId); }

    /** {@code Block.canProvidePower}, but for a trapped chest: its power is its viewers. */
    private static boolean provides(Block block) {
        String name = LegacySupport.name(block);
        return switch (name) {
            case "redstone_block", "redstone_wire", "redstone_torch", "redstone_wall_torch", "repeater", "comparator",
                 "lever", "tripwire_hook", "detector_rail", "daylight_detector" -> true;
            default -> name.endsWith("_button") || name.endsWith("_pressure_plate");
        };
    }

    /**
     * The cells 1.8 tells that a source of power changed. Not always the ones beside it: the update a new block sends
     * names what it replaced, so a redstone block or a torch set beside a rail goes unheard there until the next change.
     */
    static Set<BlockVec> told(BlockVec at, Block previous, Block now) {
        Set<BlockVec> told = new LinkedHashSet<>();
        if (source(previous)) around(at, told);
        boolean same = previous.compare(now);
        if (same ? !powers(previous).equals(powers(now)) : on(previous)) tellMore(at, previous, told);
        if (!same && (now.compare(Block.REDSTONE_WIRE) || diode(now) || torch(now) && on(now))) tellMore(at, now, told);
        return told;
    }

    private static void tellMore(BlockVec at, Block source, Set<BlockVec> told) {
        if (torch(source) || source.compare(Block.REDSTONE_WIRE)) {
            for (Direction side : Direction.values()) around(step(at, side), told);
            if (source.compare(Block.REDSTONE_WIRE) && on(source)) around(at, told);
        } else if (diode(source)) {
            BlockVec front = step(at, facing(source).opposite());
            told.add(front);
            around(front, told);
        } else if (LegacySupport.name(source).endsWith("_pressure_plate") || source.compare(Block.DETECTOR_RAIL)) {
            around(step(at, Direction.DOWN), told);
        } else if (source.getProperty("facing") != null) {
            around(step(at, attached(source).opposite()), told);
        }
    }

    /** {@code World.notifyNeighborsOfStateChange}'s order. */
    static final List<Direction> TOLD = List.of(Direction.WEST, Direction.EAST, Direction.DOWN, Direction.UP, Direction.NORTH, Direction.SOUTH);

    private static void around(BlockVec at, Set<BlockVec> told) {
        for (Direction side : TOLD) told.add(step(at, side));
    }

    /** Away from the block it hangs on. */
    private static Direction attached(Block block) {
        if (is(block, "face", "floor")) return Direction.UP;
        return is(block, "face", "ceiling") ? Direction.DOWN : facing(block);
    }

    private static Direction facing(Block block) { return Direction.valueOf(block.getProperty("facing").toUpperCase(Locale.ROOT)); }

    private static boolean torch(Block block) { return block.compare(Block.REDSTONE_TORCH) || block.compare(Block.REDSTONE_WALL_TORCH); }

    private static boolean diode(Block block) { return block.compare(Block.REPEATER) || block.compare(Block.COMPARATOR); }

    private static boolean on(Block block) {
        return source(block) && (block.compare(Block.REDSTONE_WIRE) || !powers(block).equals("false") && !powers(block).equals("0"));
    }

    private static String powers(Block block) {
        for (String property : new String[]{"powered", "lit", "power"}) if (block.getProperty(property) != null) return block.getProperty(property);
        return "";
    }

    private static boolean through(Block.Getter world, BlockVec cube) {
        for (Direction side : Direction.values()) if (strong(world, step(cube, side), side)) return true;
        return false;
    }

    /** {@code side} runs from the powered block to the source, as in 1.8. */
    private static boolean weak(Block.Getter world, BlockVec at, Direction side) {
        Block block = world.getBlock(at);
        if (!source(block)) return false;
        return switch (LegacySupport.name(block)) {
            case "redstone_block" -> true;
            case "redstone_torch" -> is(block, "lit", "true") && side != Direction.UP;
            case "redstone_wall_torch" -> is(block, "lit", "true") && !faces(block, side);
            case "repeater", "comparator" -> is(block, "powered", "true") && faces(block, side);
            case "redstone_wire" -> !is(block, "power", "0") && wirePoints(world, at, side);
            default -> is(block, "powered", "true") || block.getProperty("power") != null && !is(block, "power", "0");
        };
    }

    private static boolean strong(Block.Getter world, BlockVec at, Direction side) {
        Block block = world.getBlock(at);
        if (!weak(world, at, side)) return false;
        String name = LegacySupport.name(block);
        return switch (name) {
            case "redstone_wire", "repeater", "comparator" -> true;
            case "redstone_torch", "redstone_wall_torch" -> side == Direction.DOWN;
            case "redstone_block", "daylight_detector" -> false;
            case "tripwire_hook" -> faces(block, side);
            case "detector_rail" -> side == Direction.UP;
            default -> side == (name.endsWith("_pressure_plate") ? Direction.UP : attached(block));
        };
    }

    private static boolean wirePoints(Block.Getter world, BlockVec at, Direction side) {
        if (side.vertical()) return side == Direction.UP;
        boolean along = connects(world, at, side), back = connects(world, at, side.opposite());
        boolean across = side == Direction.NORTH || side == Direction.SOUTH
                ? connects(world, at, Direction.WEST) || connects(world, at, Direction.EAST)
                : connects(world, at, Direction.NORTH) || connects(world, at, Direction.SOUTH);
        return !across && (along || !back);
    }

    private static boolean connects(Block.Getter world, BlockVec wire, Direction side) {
        BlockVec next = step(wire, side);
        Block block = world.getBlock(next);
        if (block.compare(Block.REPEATER)) return faces(block, side) || faces(block, side.opposite());
        if (source(block)) return true;
        if (!LegacySupport.unpoweredCube(block)) return world.getBlock(next.add(0, -1, 0)).compare(Block.REDSTONE_WIRE);
        return !LegacySupport.unpoweredCube(world.getBlock(wire.add(0, 1, 0))) && world.getBlock(next.add(0, 1, 0)).compare(Block.REDSTONE_WIRE);
    }

    static BlockVec step(BlockVec at, Direction side) { return at.add(side.normalX(), side.normalY(), side.normalZ()); }

    private static boolean faces(Block block, Direction side) { return is(block, "facing", side.name().toLowerCase(Locale.ROOT)); }

    private static boolean is(Block block, String property, String value) { return value.equals(block.getProperty(property)); }
}
