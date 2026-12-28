package io.github.term4.polyp.presets.vanilla;

import io.github.term4.polyp.mechanics.durability.DurabilityConfig;
import io.github.term4.polyp.mechanics.durability.Wear;

/** Modern wear: the item's own {@code weapon} and {@code tool} components. */
public final class Durability {

    private Durability() {}

    public static DurabilityConfig config() {
        return DurabilityConfig.builder()
                .wears(Wear::notCreative)
                .ignoreChance(Wear::unbreaking)
                .breaksPastMax(false)
                .attackWear(Wear::weaponComponent)
                .blockWear(Wear::toolComponent)
                .armorWear(Wear::armorQuarter)
                .build();
    }
}
