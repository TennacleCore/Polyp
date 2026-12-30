package io.github.term4.polyp.presets.vanilla;

import io.github.term4.polyp.mechanics.knockback.KnockbackConfig;
import io.github.term4.polyp.mechanics.knockback.KnockbackPipeline;

import java.util.ArrayList;
import java.util.List;

/** 26.x melee knockback: the hurt push, then the sprint and Knockback push as a second {@code LivingEntity.knockback}. */
public final class Knockback {

    private Knockback() {}

    // knockback(0.4F, ...) widens the float
    private static final double HURT_POWER = 0.4F;

    public static KnockbackConfig melee() {
        return KnockbackConfig.builder()
                .sprintBuffer(0)
                .sprintLevel(false) // the ruleset adds it, on a full charge only
                .horizontal(HURT_POWER)
                .vertical(HURT_POWER)
                .extraHorizontal(0.5)
                .extraVertical(0.0)
                .verticalBounds(null, 0.4)
                .extraVerticalBounds(null, 0.4)
                .yawWeight(0.0)
                .extraYawWeight(1.0)
                .pitchWeight(0.0)
                .extraPitchWeight(0.0)
                .heightDelta(0.0)
                .extraHeightDelta(0.0)
                .horizontalCombine(KnockbackConfig.DirectionMode.VECTOR_ADDITION)
                .verticalCombine(KnockbackConfig.DirectionMode.SCALAR)
                .frictionH(2.0)
                .frictionV(2.0)
                .frictionModeH(KnockbackConfig.FrictionMode.DIVISOR)
                .frictionModeV(KnockbackConfig.FrictionMode.DIVISOR)
                .airborneVertical(false)
                .resistance(KnockbackConfig.Resistance.SCALE)
                .stages(KnockbackPipeline.modern())
                .quantizeVelocity(false)
                .meleeVelocityToViewers(false)
                .sendDelay(KnockbackConfig.SendDelay.TRACKER)
                .build();
    }

    /** 26.x projectile hit: the hurt push along the snapshot's direction (the flight), Punch on top ({@link KnockbackPipeline#PUSH_EXTRA}). */
    public static KnockbackConfig projectile() {
        return KnockbackConfig.builder(melee())
                .yawWeight(1.0)
                .extraHorizontal(0.6)
                .extraVertical(0.1)
                .extraYawWeight(1.0)
                .stages(new ArrayList<>(List.of(KnockbackPipeline.FRICTION, KnockbackPipeline.BASE_BOUNDS, KnockbackPipeline.COMPONENTS,
                        KnockbackPipeline.AIRBORNE_GATE, KnockbackPipeline.PUSH_EXTRA)))
                .build();
    }

    /** {@code markHurt} alone: the motion, sent as it stands. */
    public static KnockbackConfig hurt() {
        return KnockbackConfig.builder(io.github.term4.polyp.presets.vanilla18.Knockback.hurt())
                .resistance(KnockbackConfig.Resistance.SCALE)
                .quantizeVelocity(false)
                .sendDelay(KnockbackConfig.SendDelay.TRACKER)
                .build();
    }

    /** {@code base} with no hurt push: what an overdamage hit gets, the second push on an unhalved velocity. */
    public static KnockbackConfig secondPushOnly(KnockbackConfig base) {
        return KnockbackConfig.builder(base)
                .horizontal(0.0)
                .vertical(0.0)
                .frictionH(1.0)
                .frictionV(1.0)
                .frictionModeH(KnockbackConfig.FrictionMode.FACTOR)
                .frictionModeV(KnockbackConfig.FrictionMode.FACTOR)
                .horizontalBounds(KnockbackConfig.Bounds.of(null, null))
                .verticalBounds(KnockbackConfig.Bounds.of(null, null))
                .build();
    }

    /** {@code base} with a sweep's second push: 0.4 along the attacker's yaw, at level 1. */
    public static KnockbackConfig sweep(KnockbackConfig base) {
        return KnockbackConfig.builder(base).extraHorizontal(HURT_POWER).build();
    }
}
