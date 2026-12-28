package io.github.term4.polyp.mechanics.explosion;

import io.github.term4.polyp.item.Enchants;
import io.github.term4.polyp.mechanics.attribute.catalog.enchant.ProtectionEnchant;
import net.minestom.server.entity.Entity;
import net.minestom.server.entity.EquipmentSlot;
import net.minestom.server.entity.LivingEntity;
import net.minestom.server.entity.attribute.Attribute;

/** What a victim's gear takes off an explosion push, as the falloff impact it is handed. */
@FunctionalInterface
public interface PushReduction {

    double reduce(double impact, Entity victim);

    PushReduction NONE = (impact, victim) -> impact;

    /** 1.8 {@code EnchantmentProtection.func_92092_a}: a no-op below Blast Protection 7, the impact never reaching 1. */
    PushReduction LEGACY = (impact, victim) -> {
        int level = 0;
        for (EquipmentSlot slot : EquipmentSlot.armors()) level = Math.max(level, blastProtection(victim, slot));
        return level <= 0 ? impact : impact - Math.floor(impact * (level * 0.15F));
    };

    /** 26.x: {@code explosion_knockback_resistance}, Blast Protection adding 0.15 a level on every piece; netherite's plain resistance never counts. */
    PushReduction MODERN = (impact, victim) -> {
        if (!(victim instanceof LivingEntity living)) return impact;
        double resistance = living.getAttributeValue(Attribute.EXPLOSION_KNOCKBACK_RESISTANCE);
        for (EquipmentSlot slot : EquipmentSlot.armors()) resistance += 0.15 * blastProtection(victim, slot);
        return impact * (1.0 - Math.clamp(resistance, 0.0, 1.0));
    };

    private static int blastProtection(Entity victim, EquipmentSlot slot) {
        return victim instanceof LivingEntity living ? Enchants.level(living.getEquipment(slot), ProtectionEnchant.BLAST_PROTECTION.key()) : 0;
    }

    static void registerFactories() {
        io.github.term4.polyp.config.FieldFns.register(PushReduction.class, "none", "gear takes nothing off", args -> NONE);
        io.github.term4.polyp.config.FieldFns.register(PushReduction.class, "legacy", "1.8 Blast Protection floor", args -> LEGACY);
        io.github.term4.polyp.config.FieldFns.register(PushReduction.class, "modern", "explosion knockback resistance", args -> MODERN);
    }
}
