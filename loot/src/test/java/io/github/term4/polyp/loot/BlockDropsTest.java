package io.github.term4.polyp.loot;

import io.github.term4.polyp.vri.BlockDrops;
import io.github.term4.polyp.vri.BlockDrops.DropRule;
import net.kyori.adventure.key.Key;
import net.minestom.server.component.DataComponents;
import net.minestom.server.instance.block.Block;
import net.minestom.server.item.ItemStack;
import net.minestom.server.item.Material;
import net.minestom.server.item.component.EnchantmentList;
import net.minestom.server.registry.RegistryKey;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BlockDropsTest {

    private static List<ItemStack> drops(DropRule rule, Block block, ItemStack tool) {
        List<ItemStack> out = rule.drops(BlockDrops.context(null, block, tool, null, null));
        return out == null ? List.of() : out;
    }

    private static ItemStack silk(Material tool) {
        return ItemStack.of(tool).with(DataComponents.ENCHANTMENTS, new EnchantmentList(RegistryKey.of(Key.key("silk_touch")), 1));
    }

    @Test
    void toolGate() {
        DropRule v = LootHooks.vanillaBlocks(VanillaData.tables());
        assertTrue(drops(v, Block.END_STONE, ItemStack.AIR).isEmpty(), "end stone by hand");
        assertEquals(Material.END_STONE, drops(v, Block.END_STONE, ItemStack.of(Material.WOODEN_PICKAXE)).getFirst().material());
        assertTrue(drops(v, Block.OBSIDIAN, ItemStack.of(Material.IRON_PICKAXE)).isEmpty(), "obsidian wants diamond");
        assertEquals(Material.WHITE_WOOL, drops(v, Block.WHITE_WOOL, ItemStack.AIR).getFirst().material(), "wool by hand");
    }

    @Test
    void tablesDecide() {
        DropRule v = LootHooks.vanillaBlocks(VanillaData.tables());
        assertTrue(drops(v, Block.GLASS, ItemStack.of(Material.DIAMOND_PICKAXE)).isEmpty(), "glass");
        assertEquals(Material.GLASS, drops(v, Block.GLASS, silk(Material.DIAMOND_PICKAXE)).getFirst().material(), "with silk touch");
        assertEquals(Material.COBBLESTONE, drops(v, Block.STONE, ItemStack.of(Material.WOODEN_PICKAXE)).getFirst().material());
        assertTrue(drops(v, Block.BEDROCK, ItemStack.of(Material.DIAMOND_PICKAXE)).isEmpty(), "no table, nothing");
        assertEquals(2, drops(v, Block.OAK_SLAB.withProperty("type", "double"), ItemStack.AIR).getFirst().amount(), "a double slab");
        assertEquals(Material.TORCH, drops(v, Block.WALL_TORCH, ItemStack.AIR).getFirst().material(), "a wall block drops as its standing one");
        assertEquals(Material.OAK_SIGN, drops(v, Block.OAK_WALL_SIGN, ItemStack.AIR).getFirst().material());
        assertEquals(3, drops(v, Block.BOOKSHELF, ItemStack.AIR).stream().mapToInt(ItemStack::amount).sum());
    }

    @Test
    void legacyDiffers() {
        DropRule v = LootHooks.vanillaBlocks(VanillaData.tables());
        DropRule old = LootHooks.vanilla18Blocks(VanillaData.tables());
        for (int i = 0; i < 200; i++) {
            int lapis = drops(old, Block.LAPIS_ORE, ItemStack.of(Material.STONE_PICKAXE)).stream().mapToInt(ItemStack::amount).sum();
            assertTrue(lapis >= 4 && lapis <= 8, "1.8 lapis: " + lapis);
        }
        assertEquals(Material.IRON_ORE, drops(old, Block.IRON_ORE, ItemStack.of(Material.STONE_PICKAXE)).getFirst().material(), "the ore itself");
        assertEquals(Material.RAW_IRON, drops(v, Block.IRON_ORE, ItemStack.of(Material.STONE_PICKAXE)).getFirst().material(), "today's raw iron");
        for (int i = 0; i < 50; i++) {
            assertTrue(drops(old, Block.DEAD_BUSH, ItemStack.AIR).isEmpty(), "1.8: no sticks");
            assertTrue(drops(old, Block.OAK_LEAVES, ItemStack.AIR).stream().noneMatch(s -> s.material() == Material.STICK));
        }
        assertEquals(3, drops(old, Block.SNOW.withProperty("layers", "2"), ItemStack.of(Material.WOODEN_SHOVEL)).getFirst().amount(), "layers + 1");
        assertEquals(Material.COBBLESTONE, drops(old, Block.STONE, ItemStack.of(Material.WOODEN_PICKAXE)).getFirst().material(), "the rest is the tables'");
    }
}
