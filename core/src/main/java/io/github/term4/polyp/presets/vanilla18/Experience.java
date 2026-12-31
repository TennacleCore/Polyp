package io.github.term4.polyp.presets.vanilla18;

import io.github.term4.polyp.mechanics.experience.ExperienceConfig;
import io.github.term4.polyp.mechanics.experience.Orbs;

/** Orb pickup and the level curve, the same in 1.8 and 26; the orbs are 1.8's. */
public final class Experience {

    private Experience() {}

    public static ExperienceConfig config() {
        return ExperienceConfig.builder().pickupInterval(2).gains(true).orbs(Orbs.VANILLA_1_8).build();
    }
}
