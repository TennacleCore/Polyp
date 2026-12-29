package io.github.term4.polyp.mechanics.fishing;

import io.github.term4.polyp.mechanics.enchanting.RandomEnchanting;
import net.minestom.server.component.DataComponents;
import net.minestom.server.entity.Entity;
import net.minestom.server.entity.LivingEntity;
import net.minestom.server.entity.attribute.Attribute;
import net.minestom.server.instance.Instance;
import net.minestom.server.item.ItemStack;
import net.minestom.server.item.Material;
import net.minestom.server.item.component.PotionContents;
import net.minestom.server.potion.PotionType;
import net.minestom.server.registry.RegistryKey;
import net.minestom.server.world.biome.Biome;

import java.util.List;
import java.util.Set;
import java.util.function.BiFunction;
import java.util.random.RandomGenerator;

/** The vanilla fishing tables; a treasure bow, rod or book runs through {@code enchanter} at 30 levels. */
public final class FishingLoot {

    /** {@code addRandomEnchantment} / {@code enchant_with_levels}. */
    @FunctionalInterface
    public interface Enchanter {
        ItemStack enchant(ItemStack stack, int levels, RandomGenerator random);

        Enchanter NONE = (stack, levels, random) -> stack;
    }

    private record Entry(int weight, BiFunction<RandomGenerator, Enchanter, ItemStack> make) {}

    private static final Set<RegistryKey<Biome>> JUNGLES = Set.of(Biome.JUNGLE, Biome.SPARSE_JUNGLE, Biome.BAMBOO_JUNGLE);

    private static final List<Entry> FISH = List.of(
            item(60, Material.COD), item(25, Material.SALMON), item(2, Material.TROPICAL_FISH), item(13, Material.PUFFERFISH));

    private static final List<Entry> LEGACY_JUNK = List.of(
            new Entry(10, (r, e) -> legacyWorn(Material.LEATHER_BOOTS, 0.9f, r)),
            item(10, Material.LEATHER), item(10, Material.BONE), new Entry(10, (r, e) -> water()),
            item(5, Material.STRING), new Entry(2, (r, e) -> legacyWorn(Material.FISHING_ROD, 0.9f, r)),
            item(10, Material.BOWL), item(5, Material.STICK), new Entry(1, (r, e) -> ItemStack.of(Material.INK_SAC, 10)),
            item(10, Material.TRIPWIRE_HOOK), item(10, Material.ROTTEN_FLESH));

    private static final List<Entry> LEGACY_TREASURE = List.of(
            item(1, Material.LILY_PAD), item(1, Material.NAME_TAG), item(1, Material.SADDLE),
            new Entry(1, (r, e) -> e.enchant(legacyWorn(Material.BOW, 0.25f, r), 30, r)),
            new Entry(1, (r, e) -> e.enchant(legacyWorn(Material.FISHING_ROD, 0.25f, r), 30, r)),
            new Entry(1, (r, e) -> e.enchant(ItemStack.of(Material.BOOK), 30, r)));

    private static final List<Entry> MODERN_JUNK = List.of(
            item(17, Material.LILY_PAD), new Entry(10, (r, e) -> worn(Material.LEATHER_BOOTS, 0f, 0.9f, r)),
            item(10, Material.LEATHER), item(10, Material.BONE), new Entry(10, (r, e) -> water()),
            item(5, Material.STRING), new Entry(2, (r, e) -> worn(Material.FISHING_ROD, 0f, 0.9f, r)),
            item(10, Material.BOWL), item(5, Material.STICK), new Entry(1, (r, e) -> ItemStack.of(Material.INK_SAC, 10)),
            item(10, Material.TRIPWIRE_HOOK), item(10, Material.ROTTEN_FLESH));

    private static final List<Entry> MODERN_TREASURE = List.of(
            item(1, Material.NAME_TAG), item(1, Material.SADDLE),
            new Entry(1, (r, e) -> e.enchant(worn(Material.BOW, 0f, 0.25f, r), 30, r)),
            new Entry(1, (r, e) -> e.enchant(worn(Material.FISHING_ROD, 0f, 0.25f, r), 30, r)),
            new Entry(1, (r, e) -> e.enchant(ItemStack.of(Material.BOOK), 30, r)),
            item(1, Material.NAUTILUS_SHELL));

    public static final FishLoot LEGACY = legacy(RandomEnchanting.LEGACY::enchant);
    public static final FishLoot MODERN = modern(RandomEnchanting.MODERN::enchant);

    private FishingLoot() {}

    /** 1.8 {@code getFishingResult}: junk {@code 10% - 2.5%/luck - 1%/lure}, treasure {@code 5% + 1%/luck - 1%/lure}. */
    public static FishLoot legacy(Enchanter enchanter) {
        return (c, r) -> {
            float f = r.nextFloat();
            float junk = clamp(0.1f - c.luck() * 0.025f - c.lure() * 0.01f);
            float treasure = clamp(0.05f + c.luck() * 0.01f - c.lure() * 0.01f);
            if (f < junk) return List.of(pick(LEGACY_JUNK, r, enchanter));
            if (f - junk < treasure) return List.of(pick(LEGACY_TREASURE, r, enchanter));
            return List.of(pick(FISH, r, enchanter));
        };
    }

    /** 26 {@code gameplay/fishing}: junk 10 - 2 luck, treasure 5 + 2 luck in open water only, fish 85 - luck. */
    public static FishLoot modern(Enchanter enchanter) {
        return (c, r) -> {
            double luck = c.luck() + (c.angler() instanceof LivingEntity le ? le.getAttributeValue(Attribute.LUCK) : 0);
            int junk = weight(10, -2, luck), treasure = c.openWater() ? weight(5, 2, luck) : 0, fish = weight(85, -1, luck);
            int total = junk + treasure + fish;
            if (total <= 0) return List.of();
            int roll = r.nextInt(total);
            if (roll < junk) return List.of(pick(junk(c.bobber()), r, enchanter));
            if (roll < junk + treasure) return List.of(pick(MODERN_TREASURE, r, enchanter));
            return List.of(pick(FISH, r, enchanter));
        };
    }

    private static List<Entry> junk(Entity bobber) {
        Instance instance = bobber.getInstance();
        if (instance == null || !JUNGLES.contains(instance.getBiome(bobber.getPosition()))) return MODERN_JUNK;
        var withBamboo = new java.util.ArrayList<>(MODERN_JUNK);
        withBamboo.add(item(10, Material.BAMBOO));
        return withBamboo;
    }

    private static int weight(int weight, int quality, double luck) {
        return Math.max((int) Math.floor(weight + quality * luck), 0);
    }

    private static ItemStack pick(List<Entry> entries, RandomGenerator r, Enchanter enchanter) {
        int total = 0;
        for (Entry e : entries) total += e.weight();
        int roll = r.nextInt(total);
        for (Entry e : entries) {
            roll -= e.weight();
            if (roll < 0) return e.make().apply(r, enchanter);
        }
        throw new IllegalStateException();
    }

    private static Entry item(int weight, Material material) {
        return new Entry(weight, (r, e) -> ItemStack.of(material));
    }

    private static ItemStack water() {
        return ItemStack.of(Material.POTION).with(DataComponents.POTION_CONTENTS, new PotionContents(PotionType.WATER));
    }

    // WeightedRandomFishable.getItemStack
    private static ItemStack legacyWorn(Material material, float maxPercent, RandomGenerator r) {
        ItemStack stack = ItemStack.of(material);
        Integer max = stack.get(DataComponents.MAX_DAMAGE);
        if (max == null) return stack;
        int cap = (int) (maxPercent * max);
        int damage = Math.max(1, Math.min(cap, max - r.nextInt(r.nextInt(cap) + 1)));
        return stack.with(DataComponents.DAMAGE, damage);
    }

    // set_damage: a uniform share of durability left
    private static ItemStack worn(Material material, float min, float max, RandomGenerator r) {
        ItemStack stack = ItemStack.of(material);
        Integer maxDamage = stack.get(DataComponents.MAX_DAMAGE);
        if (maxDamage == null) return stack;
        float left = min + r.nextFloat() * (max - min);
        return stack.with(DataComponents.DAMAGE, (int) Math.floor((1 - clamp(left)) * maxDamage));
    }

    private static float clamp(float v) {
        return Math.max(0f, Math.min(1f, v));
    }
}
