package io.github.term4.polyp.mechanics.explosion;

import io.github.term4.polyp.mechanics.attribute.catalog.enchant.ProtectionEnchant;
import io.github.term4.polyp.testsupport.FakePlayer;
import io.github.term4.polyp.testsupport.HeadlessServerTest;
import net.minestom.server.component.DataComponents;
import net.minestom.server.coordinate.Pos;
import net.minestom.server.entity.EquipmentSlot;
import net.minestom.server.item.ItemStack;
import net.minestom.server.item.Material;
import net.minestom.server.item.component.EnchantmentList;
import net.minestom.server.registry.RegistryKey;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class PushReductionTest extends HeadlessServerTest {

    private static ItemStack blast(int level) {
        return ItemStack.of(Material.DIAMOND_CHESTPLATE)
                .with(DataComponents.ENCHANTMENTS, new EnchantmentList(RegistryKey.of(ProtectionEnchant.BLAST_PROTECTION.key()), level));
    }

    private static FakePlayer wearing(String name, int level, EquipmentSlot... slots) {
        FakePlayer player = FakePlayer.connect(flatInstance(null), new Pos(0.5, 64, 0.5), name);
        for (EquipmentSlot slot : slots) player.player.setEquipment(slot, blast(level));
        return player;
    }

    @Test
    void legacyIsANoOpAtIv() {
        FakePlayer player = wearing("PrLegacy4", 4, EquipmentSlot.CHESTPLATE);
        try {
            assertEquals(0.8, PushReduction.LEGACY.reduce(0.8, player.player), 1e-9);
        } finally {
            player.player.remove();
        }
    }

    @Test
    void legacyFloorsPastVi() {
        FakePlayer player = wearing("PrLegacy10", 10, EquipmentSlot.CHESTPLATE);
        try {
            assertEquals(0.8 - Math.floor(0.8 * (10 * 0.15F)), PushReduction.LEGACY.reduce(0.8, player.player), 1e-9);
        } finally {
            player.player.remove();
        }
    }

    @Test
    void modernStacksPerPiece() {
        FakePlayer one = wearing("PrModern1", 2, EquipmentSlot.CHESTPLATE);
        FakePlayer all = wearing("PrModernAll", 4, EquipmentSlot.armors().toArray(EquipmentSlot[]::new));
        try {
            assertEquals(0.8 * 0.7, PushReduction.MODERN.reduce(0.8, one.player), 1e-9);
            assertEquals(0.0, PushReduction.MODERN.reduce(0.8, all.player), 1e-9);
        } finally {
            one.player.remove();
            all.player.remove();
        }
    }
}
