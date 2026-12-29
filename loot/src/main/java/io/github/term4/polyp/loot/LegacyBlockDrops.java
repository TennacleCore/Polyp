package io.github.term4.polyp.loot;

import io.github.term4.polyp.vri.BlockDrops;
import io.github.term4.polyp.vri.BlockDrops.DropContext;
import net.minestom.server.item.ItemStack;
import net.minestom.server.item.Material;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Where 1.8 dropped something else than today's tables (MCP-919 {@code Block} subclasses): lapis 4 to 8, not 4 to 9;
 * iron and gold ore the ore, not the raw metal; leaves no sticks; a dead bush nothing without shears; two-tall grass
 * and ferns no seeds; snow layers {@code layers + 1} snowballs. Ice's water left below is not carried over.
 */
public final class LegacyBlockDrops {

    private LegacyBlockDrops() {}

    private static final Set<String> LEAVES = Set.of("oak_leaves", "spruce_leaves", "birch_leaves", "jungle_leaves",
            "acacia_leaves", "dark_oak_leaves");

    /** Passes on every block 1.8 dropped as the tables do. */
    public static BlockDrops.DropRule rule(LootTables tables) {
        BlockDrops.DropRule modern = LootHooks.blocks(tables);
        return ctx -> {
            String id = ctx.block().key().value();
            if (LEAVES.contains(id)) {
                List<ItemStack> drops = modern.drops(ctx);
                if (drops == null) return null;
                List<ItemStack> out = new ArrayList<>(drops);
                out.removeIf(s -> s.material() == Material.STICK);
                return out;
            }
            return switch (id) {
                case "lapis_ore" -> ctx.silkTouch() ? one(Material.LAPIS_ORE) : List.of(ItemStack.of(Material.LAPIS_LAZULI, lapis(ctx.fortune())));
                case "iron_ore" -> one(Material.IRON_ORE);
                case "gold_ore" -> one(Material.GOLD_ORE);
                case "dead_bush" -> shears(ctx) ? one(Material.DEAD_BUSH) : List.of();
                case "tall_grass" -> grass(ctx, Material.SHORT_GRASS);
                case "large_fern" -> grass(ctx, Material.FERN);
                case "snow" -> List.of(ItemStack.of(Material.SNOWBALL, layers(ctx) + 1));
                default -> null;
            };
        };
    }

    // BlockOre: 4 + nextInt(5), then quantityDroppedWithBonus
    private static int lapis(int fortune) {
        var random = ThreadLocalRandom.current();
        int count = 4 + random.nextInt(5);
        if (fortune <= 0) return count;
        return count * (Math.max(random.nextInt(fortune + 2) - 1, 0) + 1);
    }

    private static List<ItemStack> grass(DropContext ctx, Material cut) {
        boolean lower = "lower".equals(ctx.block().getProperty("half"));
        return lower && shears(ctx) ? List.of(ItemStack.of(cut, 2)) : List.of();
    }

    private static int layers(DropContext ctx) {
        String layers = ctx.block().getProperty("layers");
        return layers == null ? 1 : Integer.parseInt(layers);
    }

    private static boolean shears(DropContext ctx) {
        return ctx.tool().material() == Material.SHEARS;
    }

    private static List<ItemStack> one(Material material) {
        return List.of(ItemStack.of(material));
    }
}
