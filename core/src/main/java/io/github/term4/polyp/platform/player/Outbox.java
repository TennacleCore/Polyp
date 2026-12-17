package io.github.term4.polyp.platform.player;

import net.minestom.server.entity.Player;
import net.minestom.server.network.ConnectionState;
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
import net.minestom.server.timer.TaskSchedule;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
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

    private final PolypPlayer player;
    private final List<Held> waiting = new ArrayList<>();
    private volatile @Nullable PacketDelay stream;
    private volatile boolean active; // sticky: a player nothing ever delayed stays off the lock
    private @Nullable PacketDelay behindHit; // this player's own hit waits: all that follows joins it
    private long epoch; // bumped per flush, so a stale timeout can't release a later batch
    // the acknowledgment clock: what left at sentAt is unacknowledged; past a timeout the far end acknowledges at once
    private boolean inFlight;
    private boolean ackingAtOnce;
    private long sentAt;
    private boolean delivering; // a stand-in sends through the player again
    private volatile boolean droppingVelocity;

    Outbox(PolypPlayer player) {
        this.player = player;
    }

    @Nullable PacketDelay stream() {
        return stream;
    }

    void stream(@Nullable PacketDelay delay) {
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
            PacketDelay delay = stream != null ? stream : behindHit;
            long now = System.nanoTime();
            if (delay == null) {
                sent(now);
                return false;
            }
            if (stream == null && endsHit(p) || changesState(p) || fillsSegment(p, delay)
                    || player.getPlayerConnection().getServerState() != ConnectionState.PLAY) {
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
        if (inFlight && now - sentAt >= delay.timeoutNanos()) {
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
    }

    private void add(Held held, PacketDelay delay, long now) {
        waiting.add(held);
        if (waiting.size() > 1) return;
        long ticket = epoch;
        long from = delay.rule() == PacketDelay.Rule.UNACKNOWLEDGED ? sentAt : now;
        long deadline = from + delay.timeoutNanos();
        TIMEOUTS.schedule(() -> timeout(ticket), deadline - now, TimeUnit.NANOSECONDS);
        // Windows timers run late by up to 15.6 ms. By the clock: a hit handled at the tick's start would meet a
        // one-tick task in the player's own update, the same tick
        player.scheduler().submitTask(() -> {
            if (System.nanoTime() < deadline) return stale(ticket) ? TaskSchedule.stop() : TaskSchedule.tick(1);
            timeout(ticket);
            return TaskSchedule.stop();
        });
    }

    private synchronized boolean stale(long ticket) {
        return ticket != epoch;
    }

    private void timeout(long ticket) {
        synchronized (this) {
            if (waiting.isEmpty() || ticket != epoch) return;
            inFlight = false;
            ackingAtOnce = true;
            flush(System.nanoTime());
        }
    }

    // under the lock, so a send racing the release can't overtake it
    private void flush(long now) {
        behindHit = null;
        if (waiting.isEmpty()) return;
        epoch++;
        List<Held> batch = new ArrayList<>(waiting);
        waiting.clear();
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
        player.getPlayerConnection().sendPacket(held.packet());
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

    // Nagle's algorithm never holds a full TCP segment
    private static boolean fillsSegment(@Nullable ServerPacket p, PacketDelay delay) {
        return delay.rule() == PacketDelay.Rule.UNACKNOWLEDGED && p instanceof ChunkDataPacket;
    }

    // these change the connection's protocol state as they are written
    private static boolean changesState(@Nullable ServerPacket p) {
        return p instanceof JoinGamePacket || p instanceof StartConfigurationPacket
                || p instanceof FinishConfigurationPacket || p instanceof DisconnectPacket || p instanceof TransferPacket;
    }
}
