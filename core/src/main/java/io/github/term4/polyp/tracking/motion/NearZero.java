package io.github.term4.polyp.tracking.motion;

import net.minestom.server.coordinate.Vec;

/**
 * The start-of-tick cut on a living body's motion. {@code joined} drops x and z together, by their length; else each by itself.
 */
public record NearZero(double horizontal, double vertical, boolean joined) {

    public static final NearZero LEGACY = new NearZero(0.005, 0.005, false);
    /** 26's player branch; other living entities cut per axis. */
    public static final NearZero MODERN = new NearZero(0.003, 0.003, true);

    public double y(double y) {
        return Math.abs(y) < vertical ? 0.0 : y;
    }

    public Vec cut(Vec v) {
        double y = y(v.y());
        if (joined) {
            return v.x() * v.x() + v.z() * v.z() < horizontal * horizontal ? new Vec(0, y, 0) : v.withY(y);
        }
        return new Vec(Math.abs(v.x()) < horizontal ? 0.0 : v.x(), y, Math.abs(v.z()) < horizontal ? 0.0 : v.z());
    }
}
