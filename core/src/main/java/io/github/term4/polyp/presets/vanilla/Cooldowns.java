package io.github.term4.polyp.presets.vanilla;

import io.github.term4.polyp.mechanics.cooldown.CooldownConfig;

/** Each item's {@code use_cooldown} component. */
public final class Cooldowns {

    private Cooldowns() {}

    public static CooldownConfig config() {
        return CooldownConfig.builder().components(true).build();
    }
}
