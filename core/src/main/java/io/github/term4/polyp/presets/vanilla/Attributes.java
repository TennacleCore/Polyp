package io.github.term4.polyp.presets.vanilla;

import io.github.term4.polyp.mechanics.attribute.AttributeConfig;
import io.github.term4.polyp.mechanics.attribute.catalog.VanillaAttributes;
import io.github.term4.polyp.mechanics.attribute.catalog.effect.Absorption;
import io.github.term4.polyp.mechanics.attribute.catalog.effect.Glowing;
import io.github.term4.polyp.mechanics.attribute.catalog.effect.Infested;
import io.github.term4.polyp.mechanics.attribute.catalog.effect.Oozing;
import io.github.term4.polyp.mechanics.attribute.catalog.effect.Saturation;
import io.github.term4.polyp.mechanics.attribute.catalog.effect.Weaving;
import io.github.term4.polyp.mechanics.attribute.catalog.effect.WindCharged;
import io.github.term4.polyp.mechanics.attribute.catalog.effect.Haste;
import io.github.term4.polyp.mechanics.attribute.catalog.effect.JumpBoost;
import io.github.term4.polyp.mechanics.attribute.catalog.effect.MiningFatigue;
import io.github.term4.polyp.mechanics.attribute.catalog.effect.Strength;
import io.github.term4.polyp.mechanics.attribute.catalog.effect.Weakness;
import io.github.term4.polyp.mechanics.attribute.catalog.enchant.Breach;
import io.github.term4.polyp.mechanics.attribute.catalog.enchant.Impaling;
import io.github.term4.polyp.mechanics.attribute.catalog.enchant.Sharpness;
import io.github.term4.polyp.mechanics.attribute.catalog.enchant.SweepingEdge;
import io.github.term4.polyp.mechanics.attribute.catalog.enchant.FrostWalker;
import io.github.term4.polyp.mechanics.attribute.catalog.enchant.Mending;
import io.github.term4.polyp.mechanics.attribute.catalog.enchant.SoulSpeed;
import io.github.term4.polyp.mechanics.attribute.catalog.enchant.SwiftSneak;
import io.github.term4.polyp.mechanics.attribute.catalog.enchant.Thorns;
import io.github.term4.polyp.mechanics.attribute.defense.ArmorConfig;
import io.github.term4.polyp.mechanics.attribute.defense.ProtectionConfig;

/**
 * Modern (26.1) attribute config. Unlike {@code vanilla18.Attributes} it includes Haste / Mining Fatigue and Jump Boost,
 * which are attribute-based in 26 but dig-speed / jump-velocity mechanics in 1.8.
 */
public final class Attributes {

    private Attributes() {}

    public static AttributeConfig config() {
        return AttributeConfig.builder()
                .sources(Strength.MODERN, Weakness.MODERN, Sharpness.MODERN, Absorption.MODERN, Impaling.INSTANCE)
                .sources(VanillaAttributes.enchants())
                .sources(VanillaAttributes.effects())
                .sources(Haste.MODERN, MiningFatigue.MODERN, JumpBoost.MODERN) // modern-only: Via strips these for 1.8
                .sources(Saturation.MODERN, Glowing.MODERN, Infested.MODERN, Oozing.MODERN, Weaving.MODERN, WindCharged.MODERN)
                .sources(SwiftSneak.INSTANCE, SweepingEdge.INSTANCE, Thorns.MODERN, SoulSpeed.INSTANCE, FrostWalker.INSTANCE, Mending.INSTANCE)
                .armor(ArmorConfig.builder().formula(ArmorConfig.Formula.MODERN_TOUGHNESS).effectiveness(Breach.INSTANCE).build())
                .protection(ProtectionConfig.builder().formula(ProtectionConfig.Formula.MODERN_LINEAR).build())
                .hiddenEffects(true)
                .build();
    }
}
