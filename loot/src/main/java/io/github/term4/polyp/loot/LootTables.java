package io.github.term4.polyp.loot;

import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import io.github.term4.polyp.mechanics.enchanting.RandomEnchanting;
import net.kyori.adventure.key.Key;
import org.jetbrains.annotations.Nullable;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.URI;
import java.net.URISyntaxException;
import java.net.URL;
import java.nio.file.FileSystem;
import java.nio.file.FileSystemAlreadyExistsException;
import java.nio.file.FileSystems;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Stream;

/** The tables an app loaded, by id, with what their functions lean on. */
public final class LootTables {

    private final Map<Key, LootTable> tables;
    private final Smelting smelting;
    private final RandomEnchanting.Roll enchanting;

    private LootTables(Builder b) {
        this.tables = Map.copyOf(b.tables);
        this.smelting = b.smelting != null ? b.smelting : b.recipes;
        this.enchanting = b.enchanting;
    }

    public static Builder builder() {
        return builder(LootTypes.vanilla());
    }

    public static Builder builder(LootTypes types) {
        return new Builder(types);
    }

    /** Vanilla's {@code getLootTable}: an unknown id is the empty table. */
    public LootTable get(@Nullable Key id) {
        LootTable table = id == null ? null : tables.get(id);
        return table != null ? table : LootTable.EMPTY;
    }

    public @Nullable LootTable find(Key id) {
        return tables.get(id);
    }

    public Set<Key> ids() {
        return tables.keySet();
    }

    public Smelting smelting() {
        return smelting;
    }

    /** How {@code enchant_with_levels} rolls; the enchants themselves come from the server's registry. */
    public RandomEnchanting.Roll enchanting() {
        return enchanting;
    }

    public static final class Builder {
        private final LootReader reader;
        private final Map<Key, LootTable> tables = new HashMap<>();
        private final Smelting.Recipes recipes = new Smelting.Recipes();
        private final List<String> errors = new ArrayList<>();
        private @Nullable Smelting smelting;
        private RandomEnchanting.Roll enchanting = RandomEnchanting.Roll.MODERN;

        private Builder(LootTypes types) {
            this.reader = new LootReader(types);
        }

        public Builder table(Key id, String json) {
            return table(id, JsonParser.parseString(json));
        }

        public Builder table(Key id, JsonElement json) {
            try {
                tables.put(id, reader.table(json));
            } catch (RuntimeException e) {
                errors.add(id.asString() + ": " + e.getMessage());
            }
            return this;
        }

        /** Every {@code data/<namespace>/loot_table/**.json} under a datapack root, and its smelting recipes. */
        public Builder datapack(Path root) {
            Path data = root.resolve("data");
            if (!Files.isDirectory(data)) throw new LootException("no data folder in " + root);
            try (Stream<Path> namespaces = Files.list(data)) {
                for (Path ns : namespaces.filter(Files::isDirectory).toList()) {
                    String namespace = ns.getFileName().toString();
                    each(ns.resolve("loot_table"), (path, json) -> table(Key.key(namespace, path), json));
                    each(ns.resolve("recipe"), (path, json) -> {
                        try {
                            recipes.add(json, reader);
                        } catch (RuntimeException e) {
                            errors.add(namespace + ":recipe/" + path + ": " + e.getMessage());
                        }
                    });
                }
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
            return this;
        }

        /** {@link #datapack} from a classpath folder, in a jar or not. */
        public Builder resources(ClassLoader loader, String root) {
            URL url = loader.getResource(root + "/data");
            if (url == null) throw new LootException("no " + root + "/data on the classpath");
            try {
                URI uri = url.toURI();
                if (!"jar".equals(uri.getScheme())) return datapack(Path.of(uri).getParent());
                try (FileSystem jar = FileSystems.newFileSystem(uri, Map.of())) {
                    return datapack(jar.getPath("/" + root));
                } catch (FileSystemAlreadyExistsException open) {
                    return datapack(FileSystems.getFileSystem(uri).getPath("/" + root));
                }
            } catch (URISyntaxException | IOException e) {
                throw new LootException("could not open " + url, e);
            }
        }

        /** Replaces the datapack's recipes. */
        public Builder smelting(Smelting smelting) {
            this.smelting = smelting;
            return this;
        }

        public Builder enchanting(RandomEnchanting.Roll roll) {
            this.enchanting = roll;
            return this;
        }

        /** Throws listing every table that failed to read. */
        public LootTables build() {
            if (!errors.isEmpty()) throw new LootException(errors.size() + " loot file(s) failed:\n  " + String.join("\n  ", errors));
            return new LootTables(this);
        }

        private interface FileReader {
            void read(String path, JsonElement json);
        }

        private void each(Path dir, FileReader reader) throws IOException {
            if (!Files.isDirectory(dir)) return;
            try (Stream<Path> files = Files.walk(dir)) {
                for (Path file : files.filter(f -> f.toString().endsWith(".json")).sorted().toList()) {
                    String rel = dir.relativize(file).toString().replace('\\', '/');
                    String path = rel.substring(0, rel.length() - ".json".length());
                    JsonElement json;
                    try {
                        json = JsonParser.parseString(Files.readString(file, StandardCharsets.UTF_8));
                    } catch (RuntimeException e) {
                        errors.add(dir.getParent().getFileName() + ":" + path + ": " + e.getMessage());
                        continue;
                    }
                    reader.read(path, json);
                }
            }
        }
    }
}
