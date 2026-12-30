package io.github.term4.polyp.mechanics.projectile;

import io.github.term4.polyp.mechanics.projectile.entities.ManagedProjectile;
import io.github.term4.polyp.mechanics.projectile.entities.PearlEntity;
import io.github.term4.polyp.world.MechanicsWorld;
import net.minestom.server.collision.BoundingBox;
import net.minestom.server.collision.Shape;
import net.minestom.server.coordinate.Point;
import net.minestom.server.coordinate.Pos;
import net.minestom.server.coordinate.Vec;
import net.minestom.server.entity.Entity;
import net.minestom.server.instance.block.Block;
import net.minestom.server.instance.block.BlockFace;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;

/**
 * A pearl landing that tries spots from the contact back along the flight and teleports to the first one the
 * thrower's box fits, refusing (position echo, damage still dealt) when none does. MineMen's rule in both eras.
 *
 * @param floor      the x/z a floor or ceiling hit tries first
 * @param wall       the spots a side hit tries, in order
 * @param bodyReach  horizontal distance from a struck body's center to the landing, toward the contact
 * @param bodyHeight the landing's height on a body hit
 * @param pushOut    how far a {@link WallSpot#FREE_AXIS} spot may slide along the face to clear the box
 */
public record PearlLanding(@NotNull FloorSpot floor, @NotNull List<WallSpot> wall, double bodyReach,
                           @NotNull BodyHeight bodyHeight, @NotNull Standoff standoff, @NotNull Sides sides,
                           double pushOut) implements ProjectileBehavior {

    public enum FloorSpot { PRE_MOVE, CONTACT }

    public enum WallSpot {
        /** On the flight line, {@link #STANDOFF} off the struck face. */
        STANDOFF,
        /** The standoff spot moved {@link #STANDOFF} either way along the face, from the contact. */
        FREE_AXIS,
        PRE_MOVE,
        /** Each earlier tick of the flight, newest first, back to the spawn. */
        HISTORY
    }

    public enum BodyHeight { TARGET_FEET, CONTACT }

    public enum Standoff {
        FACE,
        /** Toward negative x/z whatever the face: east and south hits stand behind the wall (MineMen modern). */
        NEGATIVE_AXIS
    }

    /** Which ways {@link WallSpot#FREE_AXIS} moves along the face. */
    public enum Sides { BOTH, RANDOM_ONE }

    private static final Logger LOG = LoggerFactory.getLogger(PearlLanding.class);
    private static final BoundingBox PLAYER_BOX = new BoundingBox(0.6, 1.8, 0.6);
    private static final double STANDOFF = 0.4;

    public PearlLanding {
        wall = List.copyOf(wall);
    }

    @Override
    public void onImpact(ManagedProjectile p, Entity hit) {
        if (!(p instanceof PearlEntity pearl)) return;
        Point at = pearl.impactPosition() != null ? pearl.impactPosition() : pearl.getPosition();
        BlockFace face = pearl.impactFace();
        Pos target;
        if (hit != null) {
            target = bodyLanding(hit.getPosition(), at);
        } else if (face == null || pearl.impactCell() == null || pearl.impactShape() == null) {
            target = new Pos(at.x(), at.y(), at.z());
        } else {
            target = boxedIn(pearl, face);
            if (target == null) target = walkBack(pearl, at, face);
        }
        if (LOG.isDebugEnabled()) LOG.debug("pearl impact {} face {} -> {}", at, face, target == null ? "REFUSED" : target);
        if (target != null) pearl.teleportShooter(target);
        else pearl.consumeOnShooter();
    }

    private Pos bodyLanding(Pos e, Point at) {
        double dx = at.x() - e.x(), dz = at.z() - e.z();
        double m = Math.hypot(dx, dz);
        double y = bodyHeight == BodyHeight.CONTACT ? at.y() : e.y();
        return m > 1e-6 ? new Pos(e.x() + dx / m * bodyReach, y, e.z() + dz / m * bodyReach) : new Pos(e.x(), y, e.z());
    }

    /**
     * A thrower with no room to stand a block higher skips the walk-back entirely and rises to the top of their
     * own feet cell, x/z untouched - but only while standing INSIDE something. Slabs, trapdoors and water all
     * qualify; flat ground (air at the feet, block below) does not, and mid-jump refuses for the same reason.
     */
    private static @Nullable Pos boxedIn(PearlEntity pearl, BlockFace face) {
        if (face == BlockFace.BOTTOM) return null; // a ceiling hit already resolves to plane-2, the same spot
        Entity shooter = pearl.getShooter();
        if (shooter == null) return null;
        Pos from = shooter.getPosition();
        MechanicsWorld world = MechanicsWorld.of(pearl);
        if (boxFits(world, from.x(), from.y() + 1, from.z())) return null;
        int cy = (int) Math.floor(from.y());
        if (world.getBlock((int) Math.floor(from.x()), cy, (int) Math.floor(from.z()),
                Block.Getter.Condition.TYPE).air()) return null;
        return new Pos(from.x(), cy + 1, from.z());
    }

    private @Nullable Pos walkBack(PearlEntity pearl, Point at, BlockFace face) {
        // face plane from the struck cell + shape; impactPosition() clips on the contact side
        Point cell = pearl.impactCell();
        Shape shape = pearl.impactShape();
        double plane = switch (face) {
            case TOP -> cell.y() + shape.relativeEnd().y();
            case BOTTOM -> cell.y() + shape.relativeStart().y();
            case EAST -> cell.x() + shape.relativeEnd().x();
            case WEST -> cell.x() + shape.relativeStart().x();
            case SOUTH -> cell.z() + shape.relativeEnd().z();
            case NORTH -> cell.z() + shape.relativeStart().z();
        };
        Pos pre = pearl.getPosition();
        List<Pos> walk = new ArrayList<>();
        List<Pos> sliding = new ArrayList<>();
        if (face == BlockFace.TOP || face == BlockFace.BOTTOM) {
            double y = face == BlockFace.TOP ? plane : plane - 2;
            Point first = floor == FloorSpot.CONTACT ? at : pre;
            walk.add(new Pos(first.x(), y, first.z()));
            for (Pos h : pearl.stepHistory()) walk.add(new Pos(h.x(), y, h.z()));
        } else {
            int normal = face == BlockFace.EAST || face == BlockFace.WEST
                    ? face.toDirection().normalX() : face.toDirection().normalZ();
            double off = standoff == Standoff.FACE ? normal * STANDOFF : -STANDOFF;
            Pos spot = clearSpot(pre, at, face, plane + off);
            boolean xAxis = face == BlockFace.EAST || face == BlockFace.WEST;
            for (WallSpot kind : wall) {
                switch (kind) {
                    case STANDOFF -> { if (spot != null) walk.add(spot); }
                    // only the sign pointing away from the wall it rests against fits, so trying both is not a choice
                    case FREE_AXIS -> {
                        if (spot != null) {
                            int[] signs = sides == Sides.BOTH ? new int[]{-1, 1}
                                    : new int[]{ThreadLocalRandom.current().nextBoolean() ? 1 : -1};
                            for (int sign : signs) {
                                Pos c = xAxis ? new Pos(spot.x(), spot.y(), at.z() + sign * STANDOFF)
                                        : new Pos(at.x() + sign * STANDOFF, spot.y(), spot.z());
                                walk.add(c);
                                sliding.add(c);
                            }
                        }
                    }
                    case PRE_MOVE -> walk.add(pre);
                    case HISTORY -> { for (Pos h : pearl.stepHistory()) walk.add(h); }
                }
            }
        }
        MechanicsWorld world = MechanicsWorld.of(pearl);
        boolean slideZ = face == BlockFace.EAST || face == BlockFace.WEST;
        for (Pos c : walk) {
            if (boxFits(world, c.x(), c.y(), c.z())) return c;
            if (pushOut > 0 && sliding.contains(c)) {
                Pos slid = slide(world, c, slideZ);
                if (slid != null) return slid;
            }
        }
        return null;
    }

    /** The nearer clear spot along one axis, within {@link #pushOut}; null when neither side clears. */
    private @Nullable Pos slide(MechanicsWorld world, Pos c, boolean alongZ) {
        double lo = Double.POSITIVE_INFINITY, hi = Double.NEGATIVE_INFINITY;
        int x0 = (int) Math.floor(c.x() - 0.3), x1 = (int) Math.floor(c.x() + 0.3);
        int z0 = (int) Math.floor(c.z() - 0.3), z1 = (int) Math.floor(c.z() + 0.3);
        int y0 = (int) Math.floor(c.y()), y1 = (int) Math.ceil(c.y() + 1.8) - 1;
        for (int cx = x0; cx <= x1; cx++)
            for (int cz = z0; cz <= z1; cz++)
                for (int cy = y0; cy <= y1; cy++) {
                    Block block = world.getBlock(cx, cy, cz, Block.Getter.Condition.TYPE);
                    if (block.air()) continue;
                    Shape s = block.collisionShape();
                    if (s == null || !s.intersectBox(new Vec(c.x() - cx, c.y() - cy, c.z() - cz), PLAYER_BOX)) continue;
                    double base = alongZ ? cz : cx;
                    lo = Math.min(lo, base + (alongZ ? s.relativeStart().z() : s.relativeStart().x()));
                    hi = Math.max(hi, base + (alongZ ? s.relativeEnd().z() : s.relativeEnd().x()));
                }
        if (lo > hi) return null;
        double at = alongZ ? c.z() : c.x();
        double up = hi + 0.3 - at, down = lo - 0.3 - at;
        for (double d : Math.abs(up) <= Math.abs(down) ? new double[]{up, down} : new double[]{down, up}) {
            if (Math.abs(d) > pushOut) continue;
            Pos p = alongZ ? c.withZ(c.z() + d) : c.withX(c.x() + d);
            if (boxFits(world, p.x(), p.y(), p.z())) return p;
        }
        return null;
    }

    /** x/z extrapolated along the impact segment until the hit axis sits at {@code coord}; y at the contact
     *  (a flight-aligned y is ill-conditioned on steep hug-climbs). Null when degenerate. */
    private static @Nullable Pos clearSpot(Pos pre, Point at, BlockFace face, double coord) {
        double dx = at.x() - pre.x(), dz = at.z() - pre.z();
        if (dx * dx + dz * dz < 1e-12) return null; // clipped at the spawn (started inside)
        boolean xAxis = face == BlockFace.EAST || face == BlockFace.WEST;
        double d = xAxis ? dx : dz;
        if (Math.abs(d) < 1e-9) return null;
        double t = (coord - (xAxis ? pre.x() : pre.z())) / d;
        return new Pos(pre.x() + dx * t, at.y(), pre.z() + dz * t);
    }

    // hug-distance centimetres decide teleport vs refusal. Unloaded = no fit.
    private static boolean boxFits(MechanicsWorld world, double x, double y, double z) {
        int x0 = (int) Math.floor(x - 0.3), x1 = (int) Math.floor(x + 0.3);
        int z0 = (int) Math.floor(z - 0.3), z1 = (int) Math.floor(z + 0.3);
        int y0 = (int) Math.floor(y), y1 = (int) Math.ceil(y + 1.8) - 1;
        for (int cx = x0; cx <= x1; cx++)
            for (int cz = z0; cz <= z1; cz++) {
                if (!world.isChunkLoaded(cx >> 4, cz >> 4)) return false;
                for (int cy = y0; cy <= y1; cy++) {
                    Block block = world.getBlock(cx, cy, cz, Block.Getter.Condition.TYPE);
                    if (block.air()) continue;
                    Shape s = block.collisionShape();
                    if (s != null && s.intersectBox(new Vec(x - cx, y - cy, z - cz), PLAYER_BOX)) return false;
                }
            }
        return true;
    }
}
