package io.github.term4.polyp.tracking.motion;

import net.minestom.server.coordinate.Vec;

/**
 * Elytra flight for {@link MotionTracker}: one tick of fall-flying motion, before the move collides it. Selected per
 * preset via {@link VelocityConfig#glideModel}.
 */
@FunctionalInterface
public interface GlideModel {

    /**
     * @param look    unit look vector
     * @param pitch   degrees, down positive
     * @param gravity already capped for Slow Falling
     */
    Vec step(Vec motion, Vec look, float pitch, double gravity);

    /** 26 {@code LivingEntity.updateFallFlyingMovement}. */
    GlideModel VANILLA = (movement, look, pitch, gravity) -> {
        float lean = pitch * (float) (Math.PI / 180.0);
        double lookH = Math.sqrt(look.x() * look.x() + look.z() * look.z());
        double moveH = Math.sqrt(movement.x() * movement.x() + movement.z() * movement.z());
        double cos = Math.cos(lean);
        double lift = cos * cos;
        double x = movement.x(), y = movement.y() + gravity * (-1.0 + lift * 0.75), z = movement.z();
        if (y < 0.0 && lookH > 0.0) {
            double convert = y * -0.1 * lift;
            x += look.x() * convert / lookH;
            y += convert;
            z += look.z() * convert / lookH;
        }
        if (lean < 0.0F && lookH > 0.0) {
            double convert = moveH * -Math.sin(lean) * 0.04;
            x += -look.x() * convert / lookH;
            y += convert * 3.2;
            z += -look.z() * convert / lookH;
        }
        if (lookH > 0.0) {
            x += (look.x() / lookH * moveH - x) * 0.1;
            z += (look.z() / lookH * moveH - z) * 0.1;
        }
        return new Vec(x * 0.99F, y * 0.98F, z * 0.99F);
    };
}
