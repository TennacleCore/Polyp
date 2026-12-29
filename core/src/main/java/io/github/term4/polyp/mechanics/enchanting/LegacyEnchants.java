package io.github.term4.polyp.mechanics.enchanting;

import io.github.term4.polyp.mechanics.enchanting.RandomEnchanting.Option;
import net.kyori.adventure.key.Key;
import net.minestom.server.component.DataComponents;
import net.minestom.server.item.ItemStack;
import net.minestom.server.item.Material;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.IntUnaryOperator;
import java.util.function.Predicate;

/** 1.8's enchant table: weights, costs and item classes as its {@code Enchantment} subclasses hardcode them. */
public final class LegacyEnchants {

    private LegacyEnchants() {}

    private static final Map<String, Integer> TOOL_TIERS = Map.of("wooden", 15, "stone", 5, "iron", 14, "golden", 22, "diamond", 10);
    private static final Map<String, Integer> ARMOR_TIERS = Map.of("leather", 15, "chainmail", 12, "iron", 9, "golden", 25, "diamond", 10);
    private static final Set<String> TOOLS = Set.of("sword", "pickaxe", "shovel", "axe");
    private static final Set<String> ARMOR = Set.of("helmet", "chestplate", "leggings", "boots");

    // Item.getItemEnchantability
    public static int enchantability(ItemStack stack) {
        Material m = stack.material();
        if (m == Material.BOW || m == Material.FISHING_ROD || m == Material.BOOK) return 1;
        String[] parts = m.key().value().split("_", 2);
        if (parts.length != 2) return 0;
        if (TOOLS.contains(parts[1])) return TOOL_TIERS.getOrDefault(parts[0], 0);
        if (ARMOR.contains(parts[1])) return ARMOR_TIERS.getOrDefault(parts[0], 0);
        return 0;
    }

    private static Predicate<Material> suffix(String... suffixes) {
        return m -> {
            String name = m.key().value();
            for (String s : suffixes) if (name.endsWith("_" + s) && enchantability(ItemStack.of(m)) > 0) return true;
            return false;
        };
    }

    private static final Predicate<Material> ARMOR_ANY = suffix("helmet", "chestplate", "leggings", "boots");
    private static final Predicate<Material> HEAD = suffix("helmet");
    private static final Predicate<Material> TORSO = suffix("chestplate");
    private static final Predicate<Material> FEET = suffix("boots");
    private static final Predicate<Material> WEAPON = suffix("sword");
    private static final Predicate<Material> DIGGER = suffix("pickaxe", "shovel", "axe");
    private static final Predicate<Material> BOW = m -> m == Material.BOW;
    private static final Predicate<Material> ROD = m -> m == Material.FISHING_ROD;
    private static final Predicate<Material> BREAKABLE = m -> ItemStack.of(m).has(DataComponents.MAX_DAMAGE);

    // Enchantment's own: 1 + 10 * level
    private static int base(int level) { return 1 + level * 10; }

    private static Option o(String name, int id, int weight, int maxLevel, IntUnaryOperator min, IntUnaryOperator max,
                            Predicate<Material> applies) {
        return new Option(Key.key(name), id, weight, maxLevel, min, max, applies);
    }

    private static Option protection(String name, int id, int weight, int type, Predicate<Material> applies) {
        int[] base = {1, 10, 5, 5, 3}, step = {11, 8, 6, 8, 6}, spread = {20, 12, 10, 12, 15};
        return o(name, id, weight, 4, l -> base[type] + (l - 1) * step[type], l -> base[type] + (l - 1) * step[type] + spread[type], applies);
    }

    private static Option damage(String name, int id, int weight, int base, int step) {
        return o(name, id, weight, 5, l -> base + (l - 1) * step, l -> base + (l - 1) * step + 20, WEAPON);
    }

    public static final List<Option> OPTIONS = List.of(
            protection("protection", 0, 10, 0, ARMOR_ANY),
            protection("fire_protection", 1, 5, 1, ARMOR_ANY),
            protection("feather_falling", 2, 5, 2, FEET),
            protection("blast_protection", 3, 2, 3, ARMOR_ANY),
            protection("projectile_protection", 4, 5, 4, ARMOR_ANY),
            o("respiration", 5, 2, 3, l -> 10 * l, l -> 10 * l + 30, HEAD),
            o("aqua_affinity", 6, 2, 1, l -> 1, l -> 41, HEAD),
            o("thorns", 7, 1, 3, l -> 10 + 20 * (l - 1), l -> base(l) + 50, TORSO),
            o("depth_strider", 8, 2, 3, l -> 10 * l, l -> 10 * l + 15, FEET),
            damage("sharpness", 16, 10, 1, 11),
            damage("smite", 17, 5, 5, 8),
            damage("bane_of_arthropods", 18, 5, 5, 8),
            o("knockback", 19, 5, 2, l -> 5 + 20 * (l - 1), l -> base(l) + 50, WEAPON),
            o("fire_aspect", 20, 2, 2, l -> 10 + 20 * (l - 1), l -> base(l) + 50, WEAPON),
            o("looting", 21, 2, 3, l -> 15 + (l - 1) * 9, l -> base(l) + 50, WEAPON),
            o("efficiency", 32, 10, 5, l -> 1 + 10 * (l - 1), l -> base(l) + 50, DIGGER),
            o("silk_touch", 33, 1, 1, l -> 15, l -> base(l) + 50, DIGGER),
            o("unbreaking", 34, 5, 3, l -> 5 + (l - 1) * 8, l -> base(l) + 50, BREAKABLE),
            o("fortune", 35, 2, 3, l -> 15 + (l - 1) * 9, l -> base(l) + 50, DIGGER),
            o("power", 48, 10, 5, l -> 1 + (l - 1) * 10, l -> 1 + (l - 1) * 10 + 15, BOW),
            o("punch", 49, 2, 2, l -> 12 + (l - 1) * 20, l -> 12 + (l - 1) * 20 + 25, BOW),
            o("flame", 50, 2, 1, l -> 20, l -> 50, BOW),
            o("infinity", 51, 1, 1, l -> 20, l -> 50, BOW),
            o("luck_of_the_sea", 61, 2, 3, l -> 15 + (l - 1) * 9, l -> base(l) + 50, ROD),
            o("lure", 62, 2, 3, l -> 15 + (l - 1) * 9, l -> base(l) + 50, ROD));

    private static final Set<String> DAMAGE = Set.of("sharpness", "smite", "bane_of_arthropods");
    private static final Set<String> PROTECTION = Set.of("protection", "fire_protection", "feather_falling",
            "blast_protection", "projectile_protection");
    private static final Set<String> LOOT_BONUS = Set.of("looting", "fortune", "luck_of_the_sea");

    // canApplyTogether, asked of the enchant already chosen
    private static boolean compatible(Key chosen, Key candidate) {
        String a = chosen.value(), b = candidate.value();
        if (DAMAGE.contains(a)) return !DAMAGE.contains(b);
        if (PROTECTION.contains(a) && PROTECTION.contains(b)) return !a.equals(b) && (a.equals("feather_falling") || b.equals("feather_falling"));
        if (LOOT_BONUS.contains(a) && b.equals("silk_touch")) return false;
        if (a.equals("silk_touch") && b.equals("fortune")) return false;
        return !a.equals(b);
    }

    public static final RandomEnchanting.Catalog CATALOG = new RandomEnchanting.Catalog() {
        @Override public int enchantability(ItemStack stack) { return LegacyEnchants.enchantability(stack); }
        @Override public List<Option> options() { return OPTIONS; }
        @Override public boolean compatible(Key chosen, Key candidate) { return LegacyEnchants.compatible(chosen, candidate); }
    };
}
