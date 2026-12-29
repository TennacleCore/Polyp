package io.github.term4.polyp.mechanics.enchanting;

import io.github.term4.polyp.mechanics.enchanting.RandomEnchanting.Option;
import net.kyori.adventure.key.Key;
import net.minestom.server.MinecraftServer;
import net.minestom.server.component.DataComponents;
import net.minestom.server.item.ItemStack;
import net.minestom.server.item.Material;
import net.minestom.server.item.enchant.Enchantment;
import net.minestom.server.registry.RegistryKey;
import net.minestom.server.registry.RegistryTag;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

/** 26's enchants as the server's enchantment registry defines them, limited to a tag. */
public final class ModernEnchants {

    private ModernEnchants() {}

    /** {@code #minecraft:on_random_loot}, the fishing and chest loot pool. */
    public static final RandomEnchanting.Catalog ON_RANDOM_LOOT = tagged(Key.key("minecraft:on_random_loot"));

    public static RandomEnchanting.Catalog tagged(Key tag) {
        return of(() -> {
            RegistryTag<Enchantment> pool = MinecraftServer.getEnchantmentRegistry().getTag(tag);
            return pool == null ? List.of() : pool;
        });
    }

    /** {@code keys} read at each roll, since the registry may not exist yet when the catalog is made. */
    public static RandomEnchanting.Catalog of(Supplier<? extends Iterable<RegistryKey<Enchantment>>> keys) {
        return new RandomEnchanting.Catalog() {
            @Override public int enchantability(ItemStack stack) { return stack.get(DataComponents.ENCHANTABLE, 0); }

            @Override public List<Option> options() {
                var registry = MinecraftServer.getEnchantmentRegistry();
                List<Option> out = new ArrayList<>();
                int i = 0;
                for (RegistryKey<Enchantment> key : keys.get()) {
                    Enchantment e = registry.get(key);
                    if (e == null) continue;
                    Enchantment.Cost min = e.minCost(), max = e.maxCost();
                    out.add(new Option(key.key(), i++, e.weight(), e.maxLevel(),
                            l -> min.base() + min.perLevelAboveFirst() * (l - 1),
                            l -> max.base() + max.perLevelAboveFirst() * (l - 1),
                            m -> primary(e, m)));
                }
                return out;
            }

            @Override public boolean compatible(Key chosen, Key candidate) {
                if (chosen.equals(candidate)) return false;
                var registry = MinecraftServer.getEnchantmentRegistry();
                Enchantment a = registry.get(RegistryKey.of(chosen)), b = registry.get(RegistryKey.of(candidate));
                if (a == null || b == null) return true;
                return !a.exclusiveSet().contains(registry, RegistryKey.<Enchantment>of(candidate))
                        && !b.exclusiveSet().contains(registry, RegistryKey.<Enchantment>of(chosen));
            }
        };
    }

    // Enchantment.isPrimaryItem
    private static boolean primary(Enchantment e, Material m) {
        var materials = Material.staticRegistry();
        if (!e.supportedItems().contains(materials, m)) return false;
        var primary = e.primaryItems();
        return primary == null || primary.contains(materials, m);
    }
}
