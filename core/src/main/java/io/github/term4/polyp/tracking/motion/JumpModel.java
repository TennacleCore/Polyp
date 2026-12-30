package io.github.term4.polyp.tracking.motion;

/** The motY a jump takes off with. {@code boost} is Jump Boost's own term, {@code blockFactor} the block's (honey 0.5). */
@FunctionalInterface
public interface JumpModel {

    double takeoff(double strength, double boost, double blockFactor, double motY);

    JumpModel LEGACY = (strength, boost, blockFactor, motY) -> strength + boost;

    /** {@code LivingEntity.jumpFromGround}: never slows a faster rise. */
    JumpModel MODERN = (strength, boost, blockFactor, motY) -> {
        double power = strength * blockFactor + boost;
        return power <= 1.0E-5F ? motY : Math.max(power, motY);
    };
}
