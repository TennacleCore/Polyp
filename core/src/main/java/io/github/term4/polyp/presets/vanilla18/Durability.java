package io.github.term4.polyp.presets.vanilla18;

import io.github.term4.polyp.mechanics.durability.DurabilityConfig;
import io.github.term4.polyp.mechanics.durability.Wear;

/** 1.8 wear: {@code ItemSword}, {@code ItemTool}, {@code ItemShears}, and an item that breaks one use past its max. */
public final class Durability {

    private Durability() {}

    public static DurabilityConfig config() {
        return DurabilityConfig.builder()
                .wears(Wear::notCreative)
                .ignoreChance(Wear::unbreaking)
                .breaksPastMax(true)
                .attackWear(Wear::legacyWeapon)
                .blockWear(Wear::legacyTool)
                .armorWear(Wear::armorQuarter)
                .helmetWear(Wear::legacyHelmet)
                .build();
    }
}
