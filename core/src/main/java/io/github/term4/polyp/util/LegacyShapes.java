package io.github.term4.polyp.util;

import net.minestom.server.collision.BoundingBox;
import net.minestom.server.coordinate.Point;
import net.minestom.server.instance.block.Block;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * What a 1.8 client collides with, for the states where the server's shape differs. The table is Cuttlefish's,
 * recorded from 1.8.9 ({@code recorder/table.py} there).
 */
public final class LegacyShapes {

    private static final String TABLE = "/io/github/term4/polyp/legacy_shapes.txt";
    private static final Map<Integer, double[][]> COLLISIONS = read();

    private LegacyShapes() {}

    /** Whether {@code box} standing at {@code rel}, relative to {@code block}, runs into it. */
    public static boolean collides(@NotNull Block block, @NotNull Point rel, @NotNull BoundingBox box) {
        double[][] boxes = COLLISIONS.get(block.stateId());
        if (boxes == null) return block.collisionShape().intersectBox(rel, box);
        for (double[] b : boxes) {
            if (rel.x() + box.minX() < b[3] - 1e-6 && rel.x() + box.maxX() > b[0] + 1e-6
                    && rel.y() + box.minY() < b[4] - 1e-6 && rel.y() + box.maxY() > b[1] + 1e-6
                    && rel.z() + box.minZ() < b[5] - 1e-6 && rel.z() + box.maxZ() > b[2] + 1e-6) return true;
        }
        return false;
    }

    private static Map<Integer, double[][]> read() {
        Map<Integer, double[][]> collisions = new HashMap<>();
        try (InputStream in = LegacyShapes.class.getResourceAsStream(TABLE)) {
            List<Block> blocks = new ArrayList<>();
            for (String line : new String(in.readAllBytes(), StandardCharsets.UTF_8).lines().skip(1).toList()) {
                if (!line.startsWith("  ")) {
                    blocks.clear();
                    for (String name : line.split(" ")) blocks.add(Block.fromKey("minecraft:" + name));
                    continue;
                }
                String[] part = line.substring(2).split(" \\| ");
                double[][] boxes = boxes(part[1]);
                if (boxes == null) continue;
                for (Block block : blocks)
                    for (Block state : block.possibleStates())
                        if (fits(state, part[0])) collisions.put(state.stateId(), boxes);
            }
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        return collisions;
    }

    private static boolean fits(Block state, String wanted) {
        if (wanted.isBlank()) return true;
        for (String entry : wanted.split(",")) {
            String[] pair = entry.split("=");
            if (!pair[1].equals(state.getProperty(pair[0]))) return false;
        }
        return true;
    }

    private static double @Nullable [][] boxes(String text) {
        if (text.equals("=")) return null;
        if (text.equals("-")) return new double[0][];
        return Arrays.stream(text.split(", "))
                .map(box -> Arrays.stream(box.split(" ")).mapToDouble(edge -> Double.parseDouble(edge) / 16).toArray())
                .toArray(double[][]::new);
    }
}
