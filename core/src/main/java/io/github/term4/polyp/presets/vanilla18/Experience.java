package io.github.term4.polyp.presets.vanilla18;

import io.github.term4.polyp.mechanics.experience.ExperienceConfig;

/** Orb pickup and the level curve, the same in 1.8 and 26. */
public final class Experience {

    private Experience() {}

    public static ExperienceConfig config() {
        return ExperienceConfig.builder().pickupInterval(2).gains(true).build();
    }
}
