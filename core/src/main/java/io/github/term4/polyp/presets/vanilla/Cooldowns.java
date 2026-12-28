package io.github.term4.polyp.presets.vanilla;

import io.github.term4.polyp.mechanics.cooldown.CooldownConfig;
import net.minestom.server.item.Material;

/** Each item's {@code use_cooldown} component. */
public final class Cooldowns {

    private Cooldowns() {}

    public static CooldownConfig config() {
        return CooldownConfig.builder()
                .cooldown(Material.ENDER_PEARL, 20)
                .cooldown(Material.WIND_CHARGE, 10)
                .build();
    }
}
