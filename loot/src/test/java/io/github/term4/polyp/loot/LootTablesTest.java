package io.github.term4.polyp.loot;

import io.github.term4.polyp.mechanics.containers.ContainersConfigResolver.ContainerContext;
import io.github.term4.polyp.mechanics.fishing.FishLoot;
import net.minestom.server.entity.Entity;
import net.minestom.server.entity.EntityType;
import net.kyori.adventure.key.Key;
import net.kyori.adventure.nbt.CompoundBinaryTag;
import net.minestom.server.MinecraftServer;
import net.minestom.server.component.DataComponents;
import net.minestom.server.coordinate.BlockVec;
import net.minestom.server.coordinate.Vec;
import net.minestom.server.instance.block.Block;
import net.minestom.server.item.ItemStack;
import net.minestom.server.item.Material;
import net.minestom.server.item.component.EnchantmentList;
import net.minestom.server.registry.RegistryKey;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.net.URL;
import java.net.URLClassLoader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.jar.JarEntry;
import java.util.jar.JarOutputStream;
import java.util.List;
import java.util.Random;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class LootTablesTest {

    @BeforeAll
    static void server() {
        if (MinecraftServer.process() == null) MinecraftServer.init();
    }

    private static final Key ID = Key.key("test", "t");

    private static LootTables one(String json) {
        return LootTables.builder().table(ID, json).build();
    }

    private static LootContext.Builder ctx(LootTables tables, long seed) {
        return LootContext.builder(tables).random(new Random(seed));
    }

    private static int total(List<ItemStack> stacks) {
        return stacks.stream().mapToInt(ItemStack::amount).sum();
    }

    @Test
    void countSurvivesZero() {
        LootTables t = one("""
                {"pools":[{"rolls":1,"entries":[{"type":"item","name":"stone","functions":[
                  {"function":"set_count","count":0},{"function":"set_count","count":2,"add":true}]}]}]}""");
        assertEquals(2, total(t.get(ID).roll(ctx(t, 1).build())));
    }

    @Test
    void qualityFollowsLuck() {
        LootTables t = one("""
                {"pools":[{"rolls":1,"entries":[{"type":"item","name":"dirt"},{"type":"item","name":"diamond","quality":10}]}]}""");
        LootContext ctx = ctx(t, 2).luck(1).build();
        int diamonds = 0;
        for (int i = 0; i < 1000; i++) if (t.get(ID).roll(ctx).getFirst().material() == Material.DIAMOND) diamonds++;
        assertTrue(diamonds > 870 && diamonds < 960, "11 of 12 expected, got " + diamonds);
    }

    @Test
    void silkTouchAlternative() {
        LootTables t = one("""
                {"pools":[{"rolls":1,"entries":[{"type":"alternatives","children":[
                  {"type":"item","name":"glass","conditions":[{"condition":"match_tool","predicate":{"predicates":
                    {"minecraft:enchantments":[{"enchantments":"minecraft:silk_touch","levels":{"min":1}}]}}}]},
                  {"type":"item","name":"stick"}]}]}]}""");
        ItemStack silk = ItemStack.of(Material.DIAMOND_PICKAXE).with(DataComponents.ENCHANTMENTS,
                new EnchantmentList(RegistryKey.of(Key.key("silk_touch")), 1));
        assertEquals(Material.GLASS, t.get(ID).roll(ctx(t, 3).with(LootParam.TOOL, silk).build()).getFirst().material());
        assertEquals(Material.STICK, t.get(ID).roll(ctx(t, 3).with(LootParam.TOOL, ItemStack.of(Material.DIAMOND_PICKAXE)).build()).getFirst().material());
    }

    @Test
    void stacksSplitPastMax() {
        LootTables t = one("""
                {"pools":[{"rolls":1,"entries":[{"type":"item","name":"ender_pearl","functions":[{"function":"set_count","count":40}]}]}]}""");
        List<ItemStack> out = t.get(ID).roll(ctx(t, 4).build());
        assertEquals(List.of(16, 16, 8), out.stream().map(ItemStack::amount).toList());
    }

    @Test
    void fillIsSeeded() {
        LootTables t = one("""
                {"pools":[{"rolls":4,"entries":[{"type":"item","name":"iron_ingot","functions":[{"function":"set_count","count":{"min":2,"max":9}}]}]}]}""");
        ItemStack[] a = new ItemStack[27], b = new ItemStack[27];
        t.get(ID).fill(a, ctx(t, 0).seed(77).build());
        t.get(ID).fill(b, ctx(t, 0).seed(77).build());
        assertTrue(Arrays.equals(a, b));
        assertTrue(Arrays.stream(a).filter(s -> s != null).count() > 4, "split over more slots");
    }

    @Test
    void lootChestFromNbt() {
        LootTables t = one("""
                {"pools":[{"rolls":1,"entries":[{"type":"item","name":"golden_apple"}]}]}""");
        var fill = LootHooks.containers(t);
        Block loot = Block.CHEST.withNbt(CompoundBinaryTag.builder().putString("LootTable", ID.asString()).putLong("LootTableSeed", 5).build());
        ItemStack[] slots = fill.of(new ContainerContext(null, new BlockVec(0, 0, 0), loot, null, null), 27);
        assertNotNull(slots);
        assertEquals(1, Arrays.stream(slots).filter(s -> s.material() == Material.GOLDEN_APPLE).count());
        assertEquals(null, fill.of(new ContainerContext(null, new BlockVec(0, 0, 0), Block.CHEST, null, null), 27), "a crafted chest");
    }

    @Test
    void bookEnchantsStored() {
        LootTables t = one("""
                {"pools":[{"rolls":1,"entries":[{"type":"item","name":"book","functions":[
                  {"function":"enchant_with_levels","levels":30,"options":"#minecraft:on_random_loot"}]}]}]}""");
        ItemStack book = t.get(ID).roll(ctx(t, 6).build()).getFirst();
        assertEquals(Material.ENCHANTED_BOOK, book.material());
        assertFalse(book.get(DataComponents.STORED_ENCHANTMENTS).enchantments().isEmpty());
    }

    @Test
    void nestedAndLooping() {
        LootTables t = LootTables.builder()
                .table(ID, """
                        {"pools":[{"rolls":1,"entries":[{"type":"loot_table","value":"test:inner"}]}]}""")
                .table(Key.key("test", "inner"), """
                        {"pools":[{"rolls":1,"entries":[{"type":"item","name":"apple"}]},
                          {"rolls":1,"entries":[{"type":"loot_table","value":"test:inner"}]}]}""")
                .build();
        assertEquals(List.of(Material.APPLE), t.get(ID).roll(ctx(t, 7).build()).stream().map(ItemStack::material).toList());
    }

    @Test
    void unknownFailsLoad() {
        var e = assertThrows(LootException.class, () -> one("""
                {"pools":[{"rolls":1,"conditions":[{"condition":"myapp:nope"}],"entries":[]}]}"""));
        assertTrue(e.getMessage().contains("myapp:nope"), e.getMessage());
    }

    @Test
    void readsFromJar() throws Exception {
        Path jar = Files.createTempFile("pack", ".jar");
        try (var out = new JarOutputStream(Files.newOutputStream(jar))) {
            for (String dir : List.of("pack/", "pack/data/", "pack/data/myapp/", "pack/data/myapp/loot_table/", "pack/data/myapp/loot_table/chests/")) {
                out.putNextEntry(new JarEntry(dir));
                out.closeEntry();
            }
            out.putNextEntry(new JarEntry("pack/data/myapp/loot_table/chests/a.json"));
            out.write("""
                    {"pools":[{"rolls":1,"entries":[{"type":"item","name":"stick"}]}]}""".getBytes(StandardCharsets.UTF_8));
            out.closeEntry();
        }
        try (var loader = new URLClassLoader(new URL[]{jar.toUri().toURL()}, null)) {
            LootTables t = LootTables.builder().resources(loader, "pack").build();
            assertEquals(Material.STICK, t.get(Key.key("myapp:chests/a")).roll(LootContext.builder(t).build()).getFirst().material());
        } finally {
            Files.deleteIfExists(jar);
        }
    }

    @Test
    void smeltsOnFire() {
        LootTables t = LootTables.builder()
                .table(ID, """
                        {"pools":[{"rolls":1,"entries":[{"type":"item","name":"beef","functions":[{"function":"set_count","count":3},{"function":"furnace_smelt"}]}]}]}""")
                .smelting(m -> m == Material.BEEF ? ItemStack.of(Material.COOKED_BEEF) : null)
                .build();
        ItemStack out = t.get(ID).roll(ctx(t, 8).build()).getFirst();
        assertEquals(Material.COOKED_BEEF, out.material());
        assertEquals(3, out.amount());
    }


    @Test
    void vanillaFishing() {
        LootTables t = VanillaData.tables();
        Entity bobber = new Entity(EntityType.FISHING_BOBBER);
        Set<Material> treasure = Set.of(Material.NAME_TAG, Material.SADDLE, Material.NAUTILUS_SHELL, Material.ENCHANTED_BOOK, Material.BOW);
        for (boolean open : List.of(true, false)) {
            var loot = LootHooks.fishing(t, Key.key("gameplay/fishing"));
            Random random = new Random(10);
            int found = 0;
            for (int i = 0; i < 4000; i++) {
                for (ItemStack s : loot.roll(new FishLoot.Catch(null, bobber, 0, 0, open), random)) if (treasure.contains(s.material())) found++;
            }
            if (open) assertTrue(found > 100 && found < 220, "about 5% of 4000 less the rod: " + found);
            else assertEquals(0, found);
        }
    }

    @Test
    void vanillaDatapack() {
        LootTables t = VanillaData.tables();
        assertTrue(t.ids().size() > 1000, "tables: " + t.ids().size());
        ItemStack cooked = t.smelting().smelt(Material.BEEF);
        assertNotNull(cooked);
        assertEquals(Material.COOKED_BEEF, cooked.material());
        ItemStack pick = ItemStack.of(Material.DIAMOND_PICKAXE);
        for (Key id : t.ids()) {
            for (int i = 0; i < 3; i++) {
                LootContext ctx = ctx(t, i).with(LootParam.TOOL, pick).with(LootParam.BLOCK_STATE, Block.STONE)
                        .with(LootParam.ORIGIN, Vec.ZERO).build();
                t.get(id).roll(ctx);
            }
        }
        List<ItemStack> stone = t.get(Key.key("blocks/stone")).roll(ctx(t, 9).with(LootParam.TOOL, pick)
                .with(LootParam.BLOCK_STATE, Block.STONE).with(LootParam.ORIGIN, Vec.ZERO).build());
        assertEquals(Material.COBBLESTONE, stone.getFirst().material());
    }
}
