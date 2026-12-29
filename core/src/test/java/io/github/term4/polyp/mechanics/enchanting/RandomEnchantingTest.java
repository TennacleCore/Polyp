package io.github.term4.polyp.mechanics.enchanting;

import io.github.term4.polyp.mechanics.enchanting.RandomEnchanting.Pick;
import io.github.term4.polyp.testsupport.HeadlessServerTest;
import net.minestom.server.component.DataComponents;
import net.minestom.server.item.ItemStack;
import net.minestom.server.item.Material;
import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RandomEnchantingTest extends HeadlessServerTest {

    private static final Set<String> DAMAGE = Set.of("sharpness", "smite", "bane_of_arthropods");

    private static Set<String> seen(RandomEnchanting engine, Material material, Random random) {
        Set<String> all = new HashSet<>();
        for (int i = 0; i < 400; i++) {
            List<Pick> picks = engine.select(ItemStack.of(material), 30, random);
            assertFalse(picks.isEmpty(), "30 levels always enchant " + material);
            Set<String> names = new HashSet<>();
            for (Pick p : picks) assertTrue(names.add(p.key().value()), "no repeats: " + picks);
            assertTrue(names.stream().filter(DAMAGE::contains).count() <= 1, "one damage enchant: " + picks);
            all.addAll(names);
        }
        return all;
    }

    @Test
    void legacyFitsItem() {
        Random random = new Random(1);
        assertEquals(Set.of("power", "punch", "flame", "infinity", "unbreaking"), seen(RandomEnchanting.LEGACY, Material.BOW, random));
        assertEquals(Set.of("lure", "luck_of_the_sea", "unbreaking"), seen(RandomEnchanting.LEGACY, Material.FISHING_ROD, random));
        Set<String> sword = seen(RandomEnchanting.LEGACY, Material.DIAMOND_SWORD, random);
        assertTrue(sword.contains("sharpness") && !sword.contains("power") && !sword.contains("mending"), sword.toString());
    }

    @Test
    void modernFitsItem() {
        Random random = new Random(2);
        Set<String> bow = seen(RandomEnchanting.MODERN, Material.BOW, random);
        assertTrue(bow.contains("power") && !bow.contains("sharpness"), bow.toString());
        assertTrue(seen(RandomEnchanting.MODERN, Material.FISHING_ROD, random).contains("lure"));
    }

    @Test
    void bookBecomesEnchanted() {
        for (RandomEnchanting engine : List.of(RandomEnchanting.LEGACY, RandomEnchanting.MODERN)) {
            ItemStack book = engine.enchant(ItemStack.of(Material.BOOK), 30, new Random(3));
            assertEquals(Material.ENCHANTED_BOOK, book.material());
            var stored = book.get(DataComponents.STORED_ENCHANTMENTS);
            assertNotNull(stored);
            assertFalse(stored.enchantments().isEmpty());
        }
        ItemStack bow = RandomEnchanting.LEGACY.enchant(ItemStack.of(Material.BOW), 30, new Random(4));
        assertFalse(bow.get(DataComponents.ENCHANTMENTS).enchantments().isEmpty());
    }
}
