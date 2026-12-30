package io.github.term4.polyp.entity;

import io.github.term4.polyp.mechanics.mobs.path.Blocks;
import io.github.term4.polyp.world.MechanicsWorld;
import net.minestom.server.coordinate.BlockVec;
import net.minestom.server.coordinate.Point;
import net.minestom.server.coordinate.Vec;
import net.minestom.server.instance.block.Block;
import org.jetbrains.annotations.Nullable;

import java.util.Locale;

/** A rail's shape as its two exits, {@code EntityMinecartAbstract.matrix} and 26's {@code EXITS}. */
enum Track {
    NORTH_SOUTH(0, 0, -1, 0, 0, 1),
    EAST_WEST(-1, 0, 0, 1, 0, 0),
    ASCENDING_EAST(-1, -1, 0, 1, 0, 0),
    ASCENDING_WEST(-1, 0, 0, 1, -1, 0),
    ASCENDING_NORTH(0, 0, -1, 0, -1, 1),
    ASCENDING_SOUTH(0, -1, -1, 0, 0, 1),
    SOUTH_EAST(0, 0, 1, 1, 0, 0),
    SOUTH_WEST(0, 0, 1, -1, 0, 0),
    NORTH_WEST(0, 0, -1, -1, 0, 0),
    NORTH_EAST(0, 0, -1, 1, 0, 0);

    /** Over the rail's own cell. */
    static final double HEIGHT = 0.0625;

    final Vec first, second;

    Track(int x0, int y0, int z0, int x1, int y1, int z1) {
        first = new Vec(x0, y0, z0);
        second = new Vec(x1, y1, z1);
    }

    static Track of(Block rail) {
        String shape = rail.getProperty("shape");
        return shape != null ? valueOf(shape.toUpperCase(Locale.ROOT)) : NORTH_SOUTH;
    }

    /** The rail {@code point} rides: its own cell's, or the one below. */
    static @Nullable BlockVec under(MechanicsWorld world, Point point) {
        BlockVec cell = new BlockVec(point.blockX(), point.blockY(), point.blockZ());
        BlockVec below = cell.sub(0, 1, 0);
        if (Blocks.rail(world.getBlock(below))) return below;
        return Blocks.rail(world.getBlock(cell)) ? cell : null;
    }

    boolean slope() { return first.y() != 0 || second.y() != 0; }

    /** The way a cart rolls down, zero on the flat. */
    Vec downhill() {
        return first.y() != 0 ? first.withY(0) : second.y() != 0 ? second.withY(0) : Vec.ZERO;
    }

    /** {@code point} moved onto the line between the exits, y untouched. */
    Vec snap(BlockVec cell, Point point) {
        double t = progress(cell, point);
        return new Vec(startX(cell) + dx() * t, point.y(), startZ(cell) + dz() * t);
    }

    /** The height of the track at {@code point}. */
    double heightAt(BlockVec cell, Point point) {
        double rise = second.y() - first.y();
        double y = cell.y() + HEIGHT + first.y() * 0.5 + rise * progress(cell, point);
        return rise < 0 ? y + 1.0 : rise > 0 ? y + 0.5 : y;
    }

    private double dx() { return (second.x() - first.x()) * 0.5; }
    private double dz() { return (second.z() - first.z()) * 0.5; }
    private double startX(BlockVec cell) { return cell.x() + 0.5 + first.x() * 0.5; }
    private double startZ(BlockVec cell) { return cell.z() + 0.5 + first.z() * 0.5; }

    private double progress(BlockVec cell, Point point) {
        if (dx() == 0) return point.z() - cell.z();
        if (dz() == 0) return point.x() - cell.x();
        return ((point.x() - startX(cell)) * dx() + (point.z() - startZ(cell)) * dz()) * 2.0;
    }
}
