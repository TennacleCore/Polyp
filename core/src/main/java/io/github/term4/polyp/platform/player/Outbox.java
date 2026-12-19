package io.github.term4.polyp.platform.player;

import io.github.term4.polyp.platform.compatibility.LegacyShortVelocity;
import io.github.term4.polyp.world.MechanicsWorld;
import net.minestom.server.MinecraftServer;
import net.minestom.server.entity.Player;
import net.minestom.server.network.ConnectionState;
import net.minestom.server.network.NetworkBuffer;
import net.minestom.server.network.packet.PacketWriting;
import net.minestom.server.network.packet.server.BufferedPacket;
import net.minestom.server.network.packet.server.CachedPacket;
import net.minestom.server.network.packet.server.FramedPacket;
import net.minestom.server.network.packet.server.SendablePacket;
import net.minestom.server.network.packet.server.ServerPacket;
import net.minestom.server.network.packet.server.common.DisconnectPacket;
import net.minestom.server.network.packet.server.common.PingPacket;
import net.minestom.server.network.packet.server.common.TransferPacket;
import net.minestom.server.network.packet.server.configuration.FinishConfigurationPacket;
import net.minestom.server.network.packet.server.play.ChangeGameStatePacket;
import net.minestom.server.network.packet.server.play.ChunkDataPacket;
import net.minestom.server.network.packet.server.play.DeathCombatEventPacket;
import net.minestom.server.network.packet.server.play.EntityVelocityPacket;
import net.minestom.server.network.packet.server.play.JoinGamePacket;
import net.minestom.server.network.packet.server.play.PlayerPositionAndLookPacket;
import net.minestom.server.network.packet.server.play.RespawnPacket;
import net.minestom.server.network.packet.server.play.StartConfigurationPacket;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

/** One player's waiting packets, under {@link PacketDelay}. */
final class Outbox {

    /** A packet, or a {@code send} that stands in for one of {@code kind}. */
    record Held(@Nullable SendablePacket packet, @Nullable Runnable send, @Nullable Class<? extends ServerPacket> kind) {
        Held(@NotNull SendablePacket packet) {
            this(packet, null, null);
        }
    }

    // Minestom runs the whole tick in one burst, so a timeout inside the tick needs its own clock
    private static final ScheduledExecutorService TIMEOUTS = Executors.newSingleThreadScheduledExecutor(
            Thread.ofPlatform().daemon().name("polyp-packet-delay").factory());
    // Windows wakes a thread milliseconds late: wake ahead and watch the clock
    private static final long WAKE_EARLY_NANOS = System.getProperty("os.name", "").toLowerCase(Locale.ROOT)
            .startsWith("windows") ? TimeUnit.MILLISECONDS.toNanos(2) : 0;

    /** One full TCP segment (Ethernet's, with timestamps): at that much waiting, Nagle's algorithm sends. */
    private static final int SEGMENT_BYTES = 1448;
    private static final ThreadLocal<NetworkBuffer> SCRATCH = ThreadLocal.withInitial(
            () -> NetworkBuffer.resizableBuffer(SEGMENT_BYTES, MinecraftServer.getRegistries()));

    private final PolypPlayer player;
    private int waitingBytes;
    private final List<Held> waiting = new ArrayList<>();
    private volatile @Nullable PacketDelay stream;
    private volatile boolean active; // sticky: a player nothing ever delayed stays off the lock
    private @Nullable PacketDelay behindHit; // this player's own hit waits: all that follows joins it
    private volatile long epoch; // bumped per flush, so a stale timeout can't release a later batch
    // the acknowledgment clock: what left at sentAt is unacknowledged; past a timeout the far end acknowledges at once
    private boolean inFlight;
    private boolean ackingAtOnce;
    private long sentAt;
    private long sentTick;
    private boolean endsWithTick; // what waits leaves once the player's clock is past waitTick
    private long waitTick;
    private boolean delivering; // a stand-in sends through the player again
    private volatile boolean droppingVelocity;

    Outbox(PolypPlayer player) {
        this.player = player;
    }

    @Nullable PacketDelay stream() {
        return stream;
    }

    void stream(@Nullable PacketDelay delay) {
        if (delay != null && delay.holdsNothing()) delay = null;
        synchronized (this) {
            stream = delay;
            if (delay != null) active = true;
            else if (behindHit == null) flush(System.nanoTime());
        }
    }

    /** {@code true} when {@code packet} waits instead of leaving now. */
    boolean takes(@NotNull SendablePacket packet) {
        if (!active) return false;
        ServerPacket p = SendablePacket.extractServerPacket(ConnectionState.PLAY, packet);
        if (droppingVelocity && p instanceof EntityVelocityPacket v && v.entityId() == player.getEntityId()) return true;
        synchronized (this) {
            if (delivering) return false;
            long now = System.nanoTime();
            expire(now);
            PacketDelay delay = stream != null ? stream : behindHit;
            if (delay == null) {
                sent(now);
                return false;
            }
            if (stream == null && endsHit(p) || changesState(p) || fillsSegment(p, delay)
                    || player.getPlayerConnection().getServerState() != ConnectionState.PLAY) {
                if (fillsSegment(p, delay)) inFlight = false;
                flush(now);
                sent(now);
                return false;
            }
            if (!delay.admits(p) || waiting.isEmpty() && !waits(delay, now)) {
                sent(now);
                return false;
            }
            add(new Held(packet), delay, now);
            return true;
        }
    }

    /** One hit's share for this player; {@code own}: what they are sent next waits behind it. */
    void offer(@NotNull List<Held> share, @NotNull PacketDelay delay, boolean own) {
        synchronized (this) {
            long now = System.nanoTime();
            if (!active) {
                active = true;
                if (own) sent(now); // nothing was watching: a hit follows its swing
            }
            expire(now);
            if (player.isDead() || player.isRemoved() || silent(delay, now)) flush(now);
            for (Held held : share) {
                boolean waits = !player.isDead() && !player.isRemoved() && admits(delay, held)
                        && (!waiting.isEmpty() || waits(delay, now));
                if (waits) {
                    add(held, delay, now);
                } else {
                    deliver(held);
                    sent(now);
                }
            }
            if (own && !waiting.isEmpty()) behindHit = delay;
        }
    }

    /** The hit came undone: what waits leaves, then {@code held}; under a stream delay they queue as any other. */
    void passAll(@NotNull List<Held> held) {
        PacketDelay delay = stream;
        if (delay != null) {
            offer(held, delay, false);
            return;
        }
        synchronized (this) {
            long now = System.nanoTime();
            flush(now);
            for (Held h : held) deliver(h);
            sent(now);
        }
    }

    /** Runs {@code broadcast} without this player's own velocity packet, {@code exact} queued in its place. */
    void replaceOwnVelocity(@NotNull PacketDelay delay, @NotNull Runnable broadcast, @NotNull Runnable exact) {
        droppingVelocity = true;
        try {
            broadcast.run();
        } finally {
            droppingVelocity = false;
        }
        offer(List.of(new Held(null, exact, EntityVelocityPacket.class)), delay, false);
    }

    /** A packet from this player arrived (the read thread): it acknowledges all that was sent. */
    void heard() {
        if (!active) return;
        synchronized (this) {
            inFlight = false;
            ackingAtOnce = false;
            flush(System.nanoTime());
        }
    }

    /** The clock that ticks this player began a tick. */
    void tickStarted() {
        if (!active) return;
        synchronized (this) {
            expire(System.nanoTime());
        }
    }

    /** What waits leaves now, ahead of a send that goes straight to the connection. */
    void release() {
        if (!active) return;
        synchronized (this) {
            flush(System.nanoTime());
        }
    }

    /** Whether any of {@code viewers} delays its stream: Minestom's batched relays would pass it by. */
    static boolean anyDelayed(@NotNull Iterable<? extends Player> viewers) {
        for (Player viewer : viewers) if (viewer instanceof PolypPlayer op && op.outbox().stream != null) return true;
        return false;
    }

    private boolean waits(PacketDelay delay, long now) {
        if (delay.rule() == PacketDelay.Rule.NEXT_PACKET) return !silent(delay, now);
        if (inFlight && (delay.endsWithTick() ? clock() != sentTick : now - sentAt >= delay.timeoutNanos())) {
            inFlight = false;
            ackingAtOnce = true;
        }
        return inFlight;
    }

    private boolean silent(PacketDelay delay, long now) {
        return delay.rule() == PacketDelay.Rule.NEXT_PACKET && player.tickPing().enabled()
                && now - player.lastHeard() >= delay.timeoutNanos();
    }

    private void sent(long now) {
        if (inFlight || ackingAtOnce) return;
        inFlight = true;
        sentAt = now;
        sentTick = clock();
    }

    private long clock() {
        long shard = MechanicsWorld.externalTick(player);
        return shard >= 0 ? shard : InputOrder.serverTick();
    }

    // checked on every send too: this tick's first hit can land before this player's own turn to start it
    private void expire(long now) {
        if (endsWithTick && !waiting.isEmpty() && clock() != waitTick) timedOut(now);
    }

    private void timedOut(long now) {
        inFlight = false;
        ackingAtOnce = true;
        flush(now);
    }

    private void add(Held held, PacketDelay delay, long now) {
        waiting.add(held);
        if (delay.rule() == PacketDelay.Rule.UNACKNOWLEDGED && (waitingBytes += bytes(held)) >= SEGMENT_BYTES) {
            inFlight = false; // past a full segment the far end acknowledges at once; the line's end is what is in flight
            flush(now);
            return;
        }
        if (waiting.size() > 1) return;
        boolean afterSend = delay.rule() == PacketDelay.Rule.UNACKNOWLEDGED;
        endsWithTick = delay.endsWithTick();
        waitTick = afterSend ? sentTick : clock();
        long ticket = epoch;
        // under nextTick only for a player nothing ticks, hence a tick to spare
        long deadline = (afterSend ? sentAt : now) + delay.timeoutNanos() * (endsWithTick ? 2 : 1);
        TIMEOUTS.schedule(() -> timeout(ticket, deadline), deadline - now - WAKE_EARLY_NANOS, TimeUnit.NANOSECONDS);
    }

    private void timeout(long ticket, long deadline) {
        while (ticket == epoch && System.nanoTime() < deadline) Thread.onSpinWait();
        synchronized (this) {
            if (!waiting.isEmpty() && ticket == epoch) timedOut(System.nanoTime());
        }
    }

    // under the lock, so a send racing the release can't overtake it
    private void flush(long now) {
        behindHit = null;
        if (waiting.isEmpty()) return;
        epoch++;
        List<Held> batch = new ArrayList<>(waiting);
        waiting.clear();
        waitingBytes = 0;
        batch.forEach(this::deliver);
        sent(now);
    }

    private void deliver(Held held) {
        if (held.send() != null) {
            delivering = true;
            try {
                held.send().run();
            } finally {
                delivering = false;
            }
            return;
        }
        if (held.packet() instanceof PingPacket ping) player.tickPing().sent(ping.id());
        player.getPlayerConnection().sendPacket(LegacyShortVelocity.swap(player, held.packet()));
    }

    private static boolean admits(PacketDelay delay, Held held) {
        return held.kind() != null ? delay.admits(held.kind())
                : delay.admits(SendablePacket.extractServerPacket(ConnectionState.PLAY, held.packet()));
    }

    /** The hit became a death or a teleport: what it held goes first, then everything as it comes. */
    static boolean endsHit(@Nullable ServerPacket p) {
        return p instanceof PlayerPositionAndLookPacket || p instanceof RespawnPacket
                || p instanceof ChangeGameStatePacket || p instanceof DeathCombatEventPacket;
    }

    private static int bytes(Held held) {
        return switch (held.packet()) {
            case null -> 0;
            case BufferedPacket buffered -> (int) buffered.length();
            case FramedPacket framed -> (int) framed.body().capacity();
            case CachedPacket cached when cached.body(ConnectionState.PLAY) instanceof NetworkBuffer body -> (int) body.capacity();
            case SendablePacket packet -> {
                NetworkBuffer scratch = SCRATCH.get();
                scratch.clear();
                PacketWriting.writeFramedPacket(scratch, ConnectionState.PLAY,
                        SendablePacket.extractServerPacket(ConnectionState.PLAY, packet), 0); // 1.7 has no compression
                yield (int) scratch.writeIndex();
            }
        };
    }

    // a chunk is always past a segment; not worth writing twice to know
    private static boolean fillsSegment(@Nullable ServerPacket p, PacketDelay delay) {
        return delay.rule() == PacketDelay.Rule.UNACKNOWLEDGED && p instanceof ChunkDataPacket;
    }

    // these change the connection's protocol state as they are written
    private static boolean changesState(@Nullable ServerPacket p) {
        return p instanceof JoinGamePacket || p instanceof StartConfigurationPacket
                || p instanceof FinishConfigurationPacket || p instanceof DisconnectPacket || p instanceof TransferPacket;
    }
}
