package io.github.term4.polyp.mechanics.projectile;

import java.util.random.RandomGenerator;

/** One axis of a launch's random spread, before it is scaled by {@code spread}. */
@FunctionalInterface
public interface SpreadShape {

    double sample(RandomGenerator random);

    /** 1.8 {@code nextGaussian}. */
    SpreadShape GAUSSIAN = RandomGenerator::nextGaussian;
    /** 26.x {@code RandomSource.triangle(0, 1)}: bounded to ±1. */
    SpreadShape TRIANGLE = r -> r.nextDouble() - r.nextDouble();
}
