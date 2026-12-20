package io.github.term4.polyp.util;

import net.minestom.server.component.DataComponents;
import net.minestom.server.instance.block.Block;
import net.minestom.server.item.ItemStack;
import net.minestom.server.item.Material;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * How hard 1.8's blocks are and what its tools do to them. The table is Cuttlefish's, recorded from 1.8.9
 * ({@code recorder/mining.py} there).
 */
public final class LegacyMining {

    private static final String TABLE = "/io/github/term4/polyp/legacy_mining.txt";
    private static final int HAND = 0;

    /** A block and what is held: {@code speed} before enchantments. */
    public record Numbers(float hardness, float speed, boolean harvests) {}

    private static final Map<Integer, Integer> TOOLS = new HashMap<>();
    private static final Map<Integer, Numbers[]> BLOCKS = new HashMap<>();

    static { read(); }

    private LegacyMining() {}

    /** Null where 1.8 had no such block or tool, or the server gave the tool its own numbers. */
    public static @Nullable Numbers of(@NotNull Block block, @NotNull ItemStack held) {
        Numbers[] kind = BLOCKS.get(block.id());
        if (kind == null) return null;
        var tool = held.get(DataComponents.TOOL);
        if (tool == null) return kind[HAND];
        Integer column = tool.equals(held.material().prototype().get(DataComponents.TOOL)) ? TOOLS.get(held.material().id()) : null;
        return column != null ? kind[column] : null;
    }

    private static void read() {
        try (InputStream in = LegacyMining.class.getResourceAsStream(TABLE)) {
            List<String> lines = new String(in.readAllBytes(), StandardCharsets.UTF_8).lines().skip(1).toList();
            String[] tools = lines.getFirst().split(" \\| ");
            for (int i = HAND + 1; i < tools.length; i++)
                for (String name : tools[i].split(" ")) TOOLS.put(Material.fromKey("minecraft:" + name).id(), i);
            for (String line : lines.subList(1, lines.size())) {
                String[] part = line.split(" \\| "), cells = part[0].split(" ");
                Numbers[] kind = new Numbers[tools.length];
                for (int i = 0; i < kind.length; i++)
                    kind[i] = new Numbers(Float.parseFloat(cells[0]), Float.parseFloat(cells[i + 1].replace("!", "")), !cells[i + 1].startsWith("!"));
                for (String name : part[1].split(" ")) BLOCKS.put(Block.fromKey("minecraft:" + name).id(), kind);
            }
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
