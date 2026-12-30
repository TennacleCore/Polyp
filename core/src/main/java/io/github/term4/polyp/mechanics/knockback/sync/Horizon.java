package io.github.term4.polyp.mechanics.knockback.sync;

import io.github.term4.polyp.config.FieldFns;
import net.minestom.server.entity.Player;
import net.minestom.server.property.ServerProperties;
import net.minestom.server.tag.Tag;
import org.jetbrains.annotations.Nullable;

/**
 * How far ahead a sync looks: {@code share × latency + offsetMs}, in server ticks by {@code rounding}.
 *
 * @param minMs     below this raw latency the sync stays off
 * @param maxRiseMs a reading this far above the one at the victim's previous knockback keeps that one; null = no guard
 */
public record Horizon(double share, double offsetMs, Rounding rounding, double minMs, @Nullable Double maxRiseMs) {

    public enum Rounding { FLOOR, ROUND, CEIL }

    private static final Tag<Double> LAST = Tag.Transient("polyp:sync-latency");

    /** Null when the sync stays off for this reading. */
    public @Nullable Integer ticks(Player victim, double latencyMs) {
        Double last = victim.getTag(LAST);
        victim.setTag(LAST, latencyMs);
        if (latencyMs < minMs) return null;
        if (maxRiseMs != null && last != null && latencyMs - last > maxRiseMs) latencyMs = last;
        double ms = Math.max(0, share * latencyMs + offsetMs);
        double ticks = ms * ServerProperties.SERVER_TICKS_PER_SECOND.get() / 1000.0;
        return (int) switch (rounding) {
            case FLOOR -> Math.floor(ticks);
            case ROUND -> Math.round(ticks);
            case CEIL -> Math.ceil(ticks);
        };
    }

    public static void registerFactories() {
        FieldFns.register(Horizon.class, "horizon(share, offsetMs, rounding, minMs, [maxRiseMs])",
                "share x latency + offset, in ticks (floor|round|ceil); off below minMs; a rise past maxRiseMs keeps the last",
                args -> {
                    if (args.size() != 5) args.arity(4);
                    return new Horizon(args.dbl(0), args.dbl(1), args.enumOf(2, Rounding.class), args.dbl(3),
                            args.size() == 5 ? args.dbl(4) : null);
                });
    }
}
