package io.github.term4.polyp.mechanics.knockback.sync;

import io.github.term4.polyp.config.FieldFns;
import io.github.term4.polyp.platform.player.PolypPlayer;
import net.minestom.server.entity.Player;

import java.util.Arrays;

/** A player's round trip in milliseconds, as a knockback sync reads it; negative = not known yet. */
@FunctionalInterface
public interface Latency {

    double millis(Player player);

    /** Minestom's keep-alive round trip. Answered on the client's network thread, so its frame rate doesn't show. */
    Latency KEEP_ALIVE = player -> player.getLatency();

    /** How a window of samples reduces to one. */
    enum Stat { LATEST, MEAN, MEDIAN, MIN, MAX }

    /**
     * The per-tick ping ({@code PlayerConfig.tickPing} must be on). A pong is answered on the client's main thread,
     * so it carries the client's frame wait as well.
     */
    static Latency tickPing(Stat stat, int window) {
        return player -> {
            if (!(player instanceof PolypPlayer p)) return -1;
            long[] nanos = p.tickPing().recentRttNanos(stat == Stat.LATEST ? 1 : window);
            if (nanos.length == 0) return -1;
            return reduce(stat, nanos) / 1_000_000.0;
        };
    }

    static Latency fixed(double millis) {
        return player -> millis;
    }

    private static double reduce(Stat stat, long[] samples) {
        return switch (stat) {
            case LATEST -> samples[0];
            case MEAN -> Arrays.stream(samples).average().orElse(-1);
            case MIN -> Arrays.stream(samples).min().orElse(-1);
            case MAX -> Arrays.stream(samples).max().orElse(-1);
            case MEDIAN -> {
                long[] sorted = samples.clone();
                Arrays.sort(sorted);
                int mid = sorted.length / 2;
                yield sorted.length % 2 == 1 ? sorted[mid] : (sorted[mid - 1] + sorted[mid]) / 2.0;
            }
        };
    }

    static void registerFactories() {
        FieldFns.register(Latency.class, "keep-alive", "the keep-alive round trip", args -> KEEP_ALIVE);
        FieldFns.register(Latency.class, "tick-ping(stat, window)",
                "the per-tick ping's round trip over the last window pongs (latest|mean|median|min|max)",
                args -> tickPing(args.arity(2).enumOf(0, Stat.class), args.integer(1)));
        FieldFns.register(Latency.class, "fixed(millis)", "a constant round trip",
                args -> fixed(args.arity(1).dbl(0)));
    }
}
