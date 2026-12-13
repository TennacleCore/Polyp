package io.github.term4.polyp.mechanics.damage;

import io.github.term4.polyp.mechanics.attribute.catalog.enchant.ProtectionEnchant;
import io.github.term4.polyp.mechanics.damage.types.melee.MeleeDamage;
import io.github.term4.polyp.testsupport.HeadlessServerTest;
import net.minestom.server.coordinate.Pos;
import net.minestom.server.entity.EquipmentSlot;
import net.minestom.server.entity.LivingEntity;
import net.minestom.server.entity.attribute.Attribute;
import net.minestom.server.item.ItemStack;
import net.minestom.server.item.Material;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** 1.8 EntityLiving.damageEntity: inside the window, raw amounts gate and subtract; only the difference is mitigated. */
class OverdamageTest extends HeadlessServerTest {

    private static final ItemStack STONE = ItemStack.of(Material.STONE_SWORD);
    private static final float LEATHER = 18f / 25f; // 7 armor points

    @Test
    void sameHitUnderProtectionLands() {
        for (int i = 0; i < 40; i++) {
            LivingEntity attacker = wielder(new Pos(0, 64, 500 + i * 3));
            LivingEntity victim = armored(new Pos(0, 64, 501 + i * 3), 4);
            try {
                DamageSystem damage = services.damage();
                assertEquals(DamageSystem.DamageOutcome.FRESH_DAMAGE, damage.apply(hit(attacker, victim, false)));
                float after = victim.getHealth();
                assertEquals(DamageSystem.DamageOutcome.BLOCKED, damage.apply(hit(attacker, victim, false)), "a raw tie, whatever it rolls");
                assertEquals(after, victim.getHealth(), 0f);
            } finally {
                attacker.remove();
                victim.remove();
            }
        }
    }

    @Test
    void critMitigatesTheDifference() {
        for (int i = 0; i < 40; i++) {
            LivingEntity attacker = wielder(new Pos(10, 64, 500 + i * 3));
            LivingEntity victim = armored(new Pos(10, 64, 501 + i * 3), 4);
            try {
                DamageSystem damage = services.damage();
                damage.apply(hit(attacker, victim, false));
                float before = victim.getHealth();
                assertEquals(DamageSystem.DamageOutcome.OVERDAMAGE, damage.apply(hit(attacker, victim, true)));
                // stone 6 raw, the crit's 9: 3 through the armor, then one Protection IV roll of 10..20
                float rolled = (before - victim.getHealth()) / (3f * LEATHER) * 25f;
                assertEquals(Math.round(rolled), rolled, 1e-3, "a whole roll on the difference: " + rolled);
                assertTrue(rolled >= 5 - 1e-3 && rolled <= 15 + 1e-3, "25 - roll in 5..15: " + rolled);
            } finally {
                attacker.remove();
                victim.remove();
            }
        }
    }

    @Test
    void noProtectionIsLinear() {
        LivingEntity attacker = wielder(new Pos(20, 64, 500));
        LivingEntity victim = armored(new Pos(20, 64, 501), 0);
        try {
            DamageSystem damage = services.damage();
            damage.apply(hit(attacker, victim, false));
            assertEquals(20f - 6f * LEATHER, victim.getHealth(), 1e-4);
            damage.apply(hit(attacker, victim, true));
            assertEquals(20f - 9f * LEATHER, victim.getHealth(), 1e-4);
        } finally {
            attacker.remove();
            victim.remove();
        }
    }

    private static DamageSnapshot hit(LivingEntity attacker, LivingEntity victim, boolean crit) {
        return MeleeDamage.INSTANCE.snapshot(attacker, victim, crit, STONE, services);
    }

    private static LivingEntity armored(Pos pos, int protection) {
        LivingEntity le = zombie(pos);
        le.getAttribute(Attribute.ARMOR).setBaseValue(0); // a zombie's natural 2
        var key = ProtectionEnchant.PROTECTION.key();
        le.setEquipment(EquipmentSlot.HELMET, enchanted(Material.LEATHER_HELMET, key, protection));
        le.setEquipment(EquipmentSlot.CHESTPLATE, enchanted(Material.LEATHER_CHESTPLATE, key, protection));
        le.setEquipment(EquipmentSlot.LEGGINGS, enchanted(Material.LEATHER_LEGGINGS, key, protection));
        le.setEquipment(EquipmentSlot.BOOTS, enchanted(Material.LEATHER_BOOTS, key, protection));
        le.setHealth(20f);
        return le;
    }
}
