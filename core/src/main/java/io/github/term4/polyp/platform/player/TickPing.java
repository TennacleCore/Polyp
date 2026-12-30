package io.github.term4.polyp.platform.player;

import io.github.term4.polyp.Polyp;
import io.github.term4.polyp.util.tick.TickContext;
import io.github.term4.polyp.util.tick.TickPhase;
import io.github.term4.polyp.util.tick.TickSystem;
import io.github.term4.polyp.world.MechanicsWorld;
import net.minestom.server.MinecraftServer;
import net.minestom.server.entity.Player;
import net.minestom.server.network.packet.server.common.PingPacket;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.Collection;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.BiConsumer;

/**
 * A ping to the player every tick, after the tick's inputs and ahead of its tracker: Hypixel's per-tick transaction (captured
 * 2026-12-06). A pre-1.17 client answers it itself only through ViaBackwards' {@code handle-pings-as-inv-acknowledgements}.
 */
public final class TickPing {

    /** An answered tick ping; {@code rttNanos} runs from the send to the answer's arrival. */
    public record Pong(int id, long rttNanos) {}

    // positive and in the short range Via maps to 1.8 transactions; InventorySync's fences count down from -1
    private static final int IDS = 128;
    private static final AtomicBoolean INSTALLED = new AtomicBoolean();
    private static final AtomicLong MAIN_TICK = new AtomicLong(-1);
    private static final List<BiConsumer<PolypPlayer, Pong>> LISTENERS = new CopyOnWriteArrayList<>();

    private final PolypPlayer player;
    private static final int HISTORY = 64;

    private final long[] sentAt = new long[IDS + 1];
    private final long[] recent = new long[HISTORY];
    private int answered;
    private volatile boolean enabled;
    private volatile long rttNanos = -1;
    private long pingedTick = Long.MIN_VALUE;
    private int lastId;

    TickPing(PolypPlayer player) {
        this.player = player;
    }

    /** Called by {@code Polyp.init()} when installPlayerProvider is on. */
    public static void install(Polyp polyp) {
        if (!INSTALLED.compareAndSet(false, true)) return;
        TickSystem.register(TickPhase.PRE_DISPATCH, TickPing::pass);
    }

    /** Runs {@code listener} on the read thread for every answered tick ping; the returned handle removes it. */
    public static Runnable onPong(@NotNull BiConsumer<PolypPlayer, Pong> listener) {
        LISTENERS.add(listener);
        return () -> LISTENERS.remove(listener);
    }

    static boolean owns(int id) {
        return id > 0 && id <= IDS;
    }

    // 1.8: packets, then the plugin scheduler, then the worlds and their trackers
    private static void pass(TickContext ctx) {
        if (!ctx.external()) {
            long tick = InputOrder.serverTick();
            if (MAIN_TICK.getAndSet(tick) == tick) return; // a main pass per instance: the first serves all
        }
        Collection<? extends Player> players = ctx.external() ? ctx.world().players()
                : MinecraftServer.getConnectionManager().getOnlinePlayers();
        for (Player p : players) {
            if (p instanceof PolypPlayer op && ctx.owns(op)) op.tickPing().tick();
        }
    }

    private void tick() {
        if (!enabled || !take()) return;
        int id = nextId();
        sent(id);
        player.sendPacket(new PingPacket(id));
    }

    private boolean take() {
        long shard = MechanicsWorld.externalTick(player);
        long tick = shard >= 0 ? shard : InputOrder.serverTick();
        if (tick == pingedTick) return false;
        pingedTick = tick;
        return true;
    }

    public boolean enabled() {
        return enabled;
    }

    void enabled(boolean enabled) {
        this.enabled = enabled;
    }

    /** The last answered tick ping's round trip, or -1 before the first. */
    public long rttNanos() {
        return rttNanos;
    }

    /** Up to the last {@code window} round trips (at most 64), newest first. */
    public long[] recentRttNanos(int window) {
        synchronized (recent) {
            int n = Math.max(0, Math.min(window, Math.min(answered, HISTORY)));
            long[] out = new long[n];
            for (int i = 0; i < n; i++) out[i] = recent[(answered - 1 - i) % HISTORY];
            return out;
        }
    }

    /**
     * This tick's ping for the caller to send in its own place, or null when off or already sent; the tick then
     * sends none. The trip is timed from {@link #sent}.
     */
    @Nullable PingPacket claim() {
        return enabled && take() ? new PingPacket(nextId()) : null;
    }

    void sent(int id) {
        if (owns(id)) sentAt[id] = System.nanoTime();
    }

    private int nextId() {
        lastId = lastId % IDS + 1;
        return lastId;
    }

    void pong(int id) {
        if (!owns(id)) return;
        long sent = sentAt[id];
        if (sent == 0) return;
        sentAt[id] = 0;
        long rtt = System.nanoTime() - sent;
        rttNanos = rtt;
        synchronized (recent) {
            recent[answered % HISTORY] = rtt;
            answered++;
        }
        Pong pong = new Pong(id, rtt);
        for (BiConsumer<PolypPlayer, Pong> listener : LISTENERS) listener.accept(player, pong);
    }
}
