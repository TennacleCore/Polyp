package io.github.term4.polyp.presets.vanilla;

import io.github.term4.polyp.mechanics.movement.GlideConfig;

/** 26 elytra rules; the motion is {@link Movement#velocity}'s. */
public final class Glide {

    private Glide() {}

    public static GlideConfig config() {
        return GlideConfig.builder()
                .startsInLiquid(false)
                .wearInterval(20)
                .wear(1)
                .wallDamage(ctx -> (float) (ctx.speedLost() * 10.0 - 3.0))
                .fallCap(1.0)
                .build();
    }
}
