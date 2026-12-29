package io.github.term4.polyp.loot;

import net.minestom.server.MinecraftServer;
import org.junit.jupiter.api.Assumptions;

import java.nio.file.Files;
import java.nio.file.Path;

/** Vanilla's datapack, when the run names one: {@code -PvanillaData=<folder holding data/minecraft>}. */
final class VanillaData {

    private static LootTables tables;

    private VanillaData() {}

    static synchronized LootTables tables() {
        String dir = System.getProperty("polyp.vanilla-data");
        Assumptions.assumeTrue(dir != null && Files.isDirectory(Path.of(dir, "data")), "no vanilla datapack given");
        if (MinecraftServer.process() == null) MinecraftServer.init();
        if (tables == null) tables = LootTables.builder().datapack(Path.of(dir)).build();
        return tables;
    }
}
