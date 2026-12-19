package io.github.term4.polyp.platform.compatibility;

import io.github.term4.polyp.world.MechanicsWorld;
import net.minestom.server.coordinate.Point;
import net.minestom.server.tag.Tag;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Volumes of a world whose water is, or is not, swimmable. Inside one, it decides over every profile's
 * {@code suppressSwim}; outside them all, the profile decides. Nested zones: the smallest holding the player wins.
 * A shard keeps its own. A 26.4+ client's tag switches as the player crosses an edge, a round trip ahead of the
 * water, so a zone wants a little room around its water.
 */
public final class SwimZones {

    /** Block bounds, inclusive. */
    public record Zone(int minX, int minY, int minZ, int maxX, int maxY, int maxZ, boolean swimmable) {

        boolean holds(int x, int y, int z) {
            return x >= minX && x <= maxX && y >= minY && y <= maxY && z >= minZ && z <= maxZ;
        }

        long volume() {
            return (long) (maxX - minX + 1) * (maxY - minY + 1) * (maxZ - minZ + 1);
        }
    }

    private static final Tag<List<Zone>> ZONES = Tag.Transient("polyp:swim-zones");

    private SwimZones() {}

    /** The blocks from {@code a} to {@code b}, both included. Run the result to remove the zone. */
    public static @NotNull Runnable add(@NotNull MechanicsWorld world, @NotNull Point a, @NotNull Point b,
                                        boolean swimmable) {
        Zone zone = new Zone(Math.min(a.blockX(), b.blockX()), Math.min(a.blockY(), b.blockY()),
                Math.min(a.blockZ(), b.blockZ()), Math.max(a.blockX(), b.blockX()),
                Math.max(a.blockY(), b.blockY()), Math.max(a.blockZ(), b.blockZ()), swimmable);
        List<Zone> zones = zones(world);
        zones.add(zone);
        return () -> zones.remove(zone);
    }

    /** The deciding zone's answer at {@code pos}, or {@code null} where no zone holds it. */
    public static @Nullable Boolean at(@NotNull MechanicsWorld world, @NotNull Point pos) {
        List<Zone> zones = world.getTag(ZONES);
        if (zones == null || zones.isEmpty()) return null;
        int x = pos.blockX(), y = pos.blockY(), z = pos.blockZ();
        Zone best = null;
        for (Zone zone : zones) {
            // later wins a tie
            if (zone.holds(x, y, z) && (best == null || zone.volume() <= best.volume())) best = zone;
        }
        return best != null ? best.swimmable() : null;
    }

    public static @NotNull List<Zone> of(@NotNull MechanicsWorld world) {
        List<Zone> zones = world.getTag(ZONES);
        return zones != null ? List.copyOf(zones) : List.of();
    }

    private static List<Zone> zones(MechanicsWorld world) {
        List<Zone> zones = world.getTag(ZONES);
        if (zones != null) return zones;
        synchronized (SwimZones.class) {
            zones = world.getTag(ZONES);
            if (zones == null) {
                zones = new CopyOnWriteArrayList<>();
                world.setTag(ZONES, zones);
            }
            return zones;
        }
    }
}
