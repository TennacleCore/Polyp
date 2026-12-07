package io.github.term4.polyp.platform.player;

import io.github.term4.polyp.Polyp;
import net.minestom.server.MinecraftServer;
import net.minestom.server.entity.Player;
import net.minestom.server.network.packet.server.common.PingPacket;
import net.minestom.server.timer.ExecutionType;
import net.minestom.server.timer.TaskSchedule;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.BiConsumer;

/**
 * A ping to the player at the end of every tick, after the tick's hits: Hypixel's per-tick transaction (captured
 * 2026-12-06). A pre-1.17 client answers it itself only through ViaBackwards' {@code handle-pings-as-inv-acknowledgements}.
 */
public final class TickPing {

    /** An answered tick ping; {@code rttNanos} runs from the send to the answer's arrival. */
    public record Pong(int id, long rttNanos) {}

    // positive and in the short range Via maps to 1.8 transactions; InventorySync's fences count down from -1
    private static final int IDS = 128;
    private static final AtomicBoolean INSTALLED = new AtomicBoolean();
    private static final List<BiConsumer<PolypPlayer, Pong>> LISTENERS = new CopyOnWriteArrayList<>();

    private final PolypPlayer player;
    private final long[] sentAt = new long[IDS + 1];
    private volatile boolean enabled;
    private volatile long rttNanos = -1;
    private volatile boolean claimed;
    private int lastId;

    TickPing(PolypPlayer player) {
        this.player = player;
    }

    /** Called by {@code Polyp.init()} when installPlayerProvider is on. */
    public static void install(Polyp polyp) {
        if (!INSTALLED.compareAndSet(false, true)) return;
        MinecraftServer.getSchedulerManager().buildTask(TickPing::sendAll)
                .executionType(ExecutionType.TICK_END).repeat(TaskSchedule.tick(1)).schedule();
    }

    /** Runs {@code listener} on the read thread for every answered tick ping; the returned handle removes it. */
    public static Runnable onPong(@NotNull BiConsumer<PolypPlayer, Pong> listener) {
        LISTENERS.add(listener);
        return () -> LISTENERS.remove(listener);
    }

    static boolean owns(int id) {
        return id > 0 && id <= IDS;
    }

    private static void sendAll() {
        for (Player p : MinecraftServer.getConnectionManager().getOnlinePlayers()) {
            if (!(p instanceof PolypPlayer op)) continue;
            TickPing ping = op.tickPing();
            if (ping.claimed) ping.claimed = false;
            else if (ping.enabled) ping.send();
        }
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

    /**
     * This tick's ping for the caller to send in its own place, or null when off or already taken; the tick end then
     * sends none. The trip is timed from {@link #sent}.
     */
    @Nullable PingPacket claim() {
        if (!enabled || claimed) return null;
        claimed = true;
        return new PingPacket(nextId());
    }

    void sent(int id) {
        if (owns(id)) sentAt[id] = System.nanoTime();
    }

    private int nextId() {
        lastId = lastId % IDS + 1;
        return lastId;
    }

    private void send() {
        int id = nextId();
        sent(id);
        player.sendPacket(new PingPacket(id));
    }

    void pong(int id) {
        if (!owns(id)) return;
        long sent = sentAt[id];
        if (sent == 0) return;
        sentAt[id] = 0;
        long rtt = System.nanoTime() - sent;
        rttNanos = rtt;
        Pong pong = new Pong(id, rtt);
        for (BiConsumer<PolypPlayer, Pong> listener : LISTENERS) listener.accept(player, pong);
    }
}
