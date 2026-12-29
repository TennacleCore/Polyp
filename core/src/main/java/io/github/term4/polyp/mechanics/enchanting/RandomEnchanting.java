package io.github.term4.polyp.mechanics.enchanting;

import net.kyori.adventure.key.Key;
import net.minestom.server.component.DataComponents;
import net.minestom.server.item.ItemStack;
import net.minestom.server.item.Material;
import net.minestom.server.item.component.EnchantmentList;
import net.minestom.server.item.enchant.Enchantment;
import net.minestom.server.registry.RegistryKey;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.function.IntUnaryOperator;
import java.util.function.Predicate;
import java.util.random.RandomGenerator;

/**
 * Enchanting at a level cost (1.8 {@code buildEnchantmentList}, 26 {@code selectEnchantment}): roll the cost off the
 * item's enchantability, take each enchant's highest level the cost fits, pick by weight, then keep picking compatible
 * ones while {@code nextInt(50) <= cost}, halving it each time.
 */
public final class RandomEnchanting {

    /** @param order 1.8 hashes candidates by effect id, which sets its pick order; 26 keeps {@code options} order */
    public record Option(Key key, int order, int weight, int maxLevel, IntUnaryOperator minCost, IntUnaryOperator maxCost,
                         Predicate<Material> applies) {}

    public record Pick(Key key, int level) {}

    /** The enchants an era offers. */
    public interface Catalog {
        /** 0: not enchantable. */
        int enchantability(ItemStack stack);

        List<Option> options();

        /** Whether {@code candidate} may join an item already holding {@code chosen}. */
        boolean compatible(Key chosen, Key candidate);
    }

    public enum Roll {
        /** Halves enchantability first, keeps looping past an empty pool, candidates in a hash map. */
        LEGACY,
        /** Quarter-enchantability dice, stops at an empty pool, candidates in order. */
        MODERN
    }

    public static final RandomEnchanting LEGACY = new RandomEnchanting(LegacyEnchants.CATALOG, Roll.LEGACY);
    public static final RandomEnchanting MODERN = new RandomEnchanting(ModernEnchants.ON_RANDOM_LOOT, Roll.MODERN);

    private final Catalog catalog;
    private final Roll roll;

    public RandomEnchanting(Catalog catalog, Roll roll) {
        this.catalog = catalog;
        this.roll = roll;
    }

    /** {@code addRandomEnchantment} / {@code enchantItem}: a book becomes an enchanted book carrying them as stored. */
    public ItemStack enchant(ItemStack stack, int levels, RandomGenerator random) {
        List<Pick> picks = select(stack, levels, random);
        boolean book = stack.material() == Material.BOOK;
        if (book) stack = ItemStack.of(Material.ENCHANTED_BOOK, stack.amount());
        if (picks.isEmpty()) return stack;
        var component = book ? DataComponents.STORED_ENCHANTMENTS : DataComponents.ENCHANTMENTS;
        EnchantmentList list = stack.get(component, EnchantmentList.EMPTY);
        for (Pick pick : picks) list = list.with(RegistryKey.of(pick.key()), pick.level());
        return stack.with(component, list);
    }

    public List<Pick> select(ItemStack stack, int levels, RandomGenerator random) {
        int enchantability = catalog.enchantability(stack);
        List<Pick> picks = new ArrayList<>();
        if (enchantability <= 0) return picks;
        int cost = cost(enchantability, levels, random);
        boolean book = stack.material() == Material.BOOK;
        Map<Integer, Candidate> pool = roll == Roll.LEGACY ? new HashMap<>() : new java.util.LinkedHashMap<>();
        for (Option o : catalog.options()) {
            if (!book && !o.applies().test(stack.material())) continue;
            for (int level = o.maxLevel(); level >= 1; level--) {
                if (cost >= o.minCost().applyAsInt(level) && cost <= o.maxCost().applyAsInt(level)) {
                    pool.put(o.order(), new Candidate(o, level));
                    break;
                }
            }
        }
        if (pool.isEmpty()) return picks;
        picks.add(weighted(pool.values(), random));
        for (int left = cost; random.nextInt(50) <= left; left /= 2) {
            for (Iterator<Candidate> it = pool.values().iterator(); it.hasNext(); ) {
                Key candidate = it.next().option().key();
                for (Pick chosen : picks) {
                    if (!catalog.compatible(chosen.key(), candidate)) {
                        it.remove();
                        break;
                    }
                }
            }
            if (pool.isEmpty()) {
                if (roll == Roll.MODERN) break;
                continue;
            }
            picks.add(weighted(pool.values(), random));
        }
        return picks;
    }

    private int cost(int enchantability, int levels, RandomGenerator r) {
        float span;
        if (roll == Roll.LEGACY) {
            int half = enchantability / 2;
            int cost = 1 + r.nextInt((half >> 1) + 1) + r.nextInt((half >> 1) + 1) + levels;
            span = (r.nextFloat() + r.nextFloat() - 1.0f) * 0.15f;
            return Math.max(1, (int) (cost * (1.0f + span) + 0.5f));
        }
        int cost = levels + 1 + r.nextInt(enchantability / 4 + 1) + r.nextInt(enchantability / 4 + 1);
        span = (r.nextFloat() + r.nextFloat() - 1.0f) * 0.15f;
        return Math.max(1, Math.round(cost + cost * span));
    }

    private record Candidate(Option option, int level) {}

    private static Pick weighted(Collection<Candidate> pool, RandomGenerator r) {
        int total = 0;
        for (Candidate c : pool) total += c.option().weight();
        int roll = r.nextInt(total);
        for (Candidate c : pool) {
            roll -= c.option().weight();
            if (roll < 0) return new Pick(c.option().key(), c.level());
        }
        throw new IllegalStateException();
    }
}
