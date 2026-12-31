package io.github.term4.polyp.presets.vanilla;

import io.github.term4.polyp.mechanics.experience.ExperienceConfig;
import io.github.term4.polyp.mechanics.experience.Orbs;

/** The 1.8 pickup and curve with 26's orbs. */
public final class Experience {

    private Experience() {}

    public static ExperienceConfig config() {
        return io.github.term4.polyp.presets.vanilla18.Experience.config().toBuilder().orbs(Orbs.MODERN).build();
    }
}
