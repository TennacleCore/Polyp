package io.github.term4.polyp.platform.player;

import net.minestom.server.entity.Player;
import net.minestom.server.network.ConnectionState;
import net.minestom.server.network.packet.server.SendablePacket;
import net.minestom.server.network.packet.server.ServerPacket;
import net.minestom.server.network.packet.server.play.ChangeGameStatePacket;
import net.minestom.server.network.packet.server.play.DamageEventPacket;
import net.minestom.server.network.packet.server.play.DeathCombatEventPacket;
import net.minestom.server.network.packet.server.play.EntityAnimationPacket;
import net.minestom.server.network.packet.server.play.EntityAttributesPacket;
import net.minestom.server.network.packet.server.play.EntityMetaDataPacket;
import net.minestom.server.network.packet.server.play.EntityStatusPacket;
import net.minestom.server.network.packet.server.play.EntityVelocityPacket;
import net.minestom.server.network.packet.server.play.PlayerPositionAndLookPacket;
import net.minestom.server.network.packet.server.common.PingPacket;
import net.minestom.server.network.packet.server.play.RespawnPacket;
import net.minestom.server.network.packet.server.play.UpdateHealthPacket;
import net.minestom.server.ServerFlag;
import net.minestom.server.timer.TaskSchedule;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

/**
 * Hypixel's hit: viewers see the hurt flash and crits at once, and each player's share of the rest leaves when that
 * player's next packet arrives, from the read thread. What else the victim is sent waits behind it. On Hypixel this is
 * Nagle's algorithm against a 40 ms delayed ACK, and covers all it sends (captured 2026-12-06). Batched viewer relays
 * ({@code PacketViewableUtils}) reach the socket without passing here.
 */
public final class HitHold {

    /**
     * Where a network's tick runs its stages, in ms from the tick's start. A held hit leaves by the next tick's start;
     * with {@link TickPing} on, a player not heard from since the previous tick's flush gets it at once.
     */
    public record Stages(int attack, int flush) {
        /** Hypixel's, from packet phases (2026-12-06): attacks 10 ms in, tracker relays and keep-alives 11 ms later. */
        public static final Stages HYPIXEL = new Stages(10, 21);

        long cutoffNanos() {
            return TimeUnit.MILLISECONDS.toNanos(TICK_MS - attack);
        }

        long silenceNanos() {
            return TimeUnit.MILLISECONDS.toNanos(TICK_MS - (flush - attack));
        }
    }

    private static final int TICK_MS = 1000 / ServerFlag.SERVER_TICKS_PER_SECOND;
    private static final ThreadLocal<HitHold> OPEN = new ThreadLocal<>();
    // Minestom runs the whole tick in one burst, so a cutoff inside the tick needs its own clock
    private static final ScheduledExecutorService CUTOFF = Executors.newSingleThreadScheduledExecutor(
            Thread.ofPlatform().daemon().name("polyp-hit-cutoff").factory());

    private record Held(@NotNull PolypPlayer to, @Nullable SendablePacket packet, @Nullable Runnable send) {}

    private final PolypPlayer victim; // of the hit opened here; what is armed here is for this player, from any hit
    private final List<Held> opening = new ArrayList<>(); // the hit in progress, tick thread only
    private final List<Held> armed = new ArrayList<>();
    private volatile boolean armedHit; // this player's own hit: all that follows waits behind it
    private long epoch; // bumped per release, so a stale cutoff can't release a later hit
    private boolean spoiled;
    private boolean dropOwnVelocity;

    HitHold(PolypPlayer victim) {
        this.victim = victim;
    }

    /**
     * Runs {@code hit} with its packets held for each recipient's next packet. Inside a hold already open for
     * {@code victim}, it joins that one.
     */
    public static void hold(@NotNull PolypPlayer victim, @NotNull Stages stages, @NotNull Runnable hit) {
        if (OPEN.get() == victim.hitHold()) {
            hit.run();
            return;
        }
        Scope scope = open(victim, stages);
        try {
            scope.run(hit);
        } finally {
            scope.close();
        }
    }

    /** A hit landed in steps: only what its {@link Scope#run steps} send is held, and {@link Scope#close} seals it. */
    public static @NotNull Scope open(@NotNull PolypPlayer victim, @NotNull Stages stages) {
        return new Scope(victim.hitHold(), stages);
    }

    // a blast: the explosion packet goes out between the damage and the push, ahead of the hold (2026-12-13)
    public static final class Scope {
        private final HitHold hold;
        private final Stages stages;
        private boolean closed;

        private Scope(HitHold hold, Stages stages) {
            this.hold = hold;
            this.stages = stages;
        }

        public void run(@NotNull Runnable step) {
            HitHold outer = OPEN.get();
            if (outer == hold) {
                step.run();
                return;
            }
            OPEN.set(hold);
            try {
                step.run();
            } finally {
                OPEN.set(outer);
            }
        }

        public void close() {
            if (closed) return;
            closed = true;
            hold.seal(stages);
        }
    }

    /** Whether a hit on {@code victim} is being held right now. */
    public static boolean holding(@NotNull Player victim) {
        HitHold hold = OPEN.get();
        return hold != null && hold.victim == victim && !hold.spoiled;
    }

    /** Sends {@code send} with the held hit when {@code victim}'s is open; {@code false}: nothing is held, send it now. */
    public static boolean defer(@NotNull Player victim, @NotNull Runnable send) {
        if (!holding(victim)) return false;
        OPEN.get().opening.add(new Held(OPEN.get().victim, null, send));
        return true;
    }

    /** The victim's velocity goes out another way (the exact 1.8 short): its own velocity packet goes nowhere. */
    public static void dropOwnVelocity(@NotNull Player victim) {
        if (holding(victim)) OPEN.get().dropOwnVelocity = true;
    }

    /** {@code true} when {@code packet} for {@code to} joined the open hold instead of leaving now. */
    static boolean capture(@NotNull PolypPlayer to, @NotNull SendablePacket packet) {
        HitHold hold = OPEN.get();
        if (hold == null) return to.hitHold().join(packet);
        if (hold.spoiled) return false;
        ServerPacket p = SendablePacket.extractServerPacket(ConnectionState.PLAY, packet);
        if (to == hold.victim) {
            if (spoils(p)) {
                // the hit became a death or a teleport: what it held goes first, then everything as it comes
                hold.spoiled = true;
                for (Held held : hold.opening) held.to().hitHold().release(-1);
                deliver(hold.opening);
                hold.opening.clear();
                return false;
            }
            if (hold.dropOwnVelocity && p instanceof EntityVelocityPacket v && v.entityId() == to.getEntityId()) return true;
        } else if (flash(hold.victim, p)) {
            return false;
        }
        hold.opening.add(new Held(to, packet, null));
        return true;
    }

    private static boolean spoils(ServerPacket p) {
        return p instanceof PlayerPositionAndLookPacket || p instanceof RespawnPacket
                || p instanceof ChangeGameStatePacket || p instanceof DeathCombatEventPacket;
    }

    // what viewers see the moment the hit lands
    private static boolean flash(Player victim, ServerPacket p) {
        int id = victim.getEntityId();
        return p instanceof DamageEventPacket d && d.targetEntityId() == id
                || p instanceof EntityAnimationPacket a && a.entityId() == id
                || p instanceof EntityStatusPacket s && s.entityId() == id && s.status() == 2;
    }

    // Hypixel sends the victim nothing until the release (2026-12-06), its tick transaction included: so only an
    // earlier one's answer can release the hit
    private boolean join(SendablePacket packet) {
        if (!armedHit) return false;
        if (spoils(SendablePacket.extractServerPacket(ConnectionState.PLAY, packet))) {
            release(-1);
            return false;
        }
        synchronized (this) {
            if (armed.isEmpty()) return false;
            armed.add(new Held(victim, packet, null));
            return true;
        }
    }

    /** A packet from this player arrived (the read thread): what is armed for them leaves now. */
    void heard() {
        release(-1);
    }

    private void seal(Stages stages) {
        Map<PolypPlayer, List<Held>> shares = new LinkedHashMap<>();
        for (Held held : opening) shares.computeIfAbsent(held.to(), to -> new ArrayList<>()).add(held);
        opening.clear();
        spoiled = false;
        dropOwnVelocity = false;
        shares.forEach((to, share) -> {
            if (to == victim) to.hitHold().arm(staged(share, to.tickPing().claim()), stages, true);
            else to.hitHold().arm(share, stages, false);
        });
    }

    private void arm(List<Held> batch, Stages stages, boolean ownHit) {
        boolean now = victim.isDead() || victim.isRemoved()
                || victim.tickPing().enabled() && System.nanoTime() - victim.lastHeard() >= stages.silenceNanos();
        long ticket;
        synchronized (this) {
            armed.addAll(batch);
            armedHit |= ownHit;
            ticket = epoch;
        }
        if (now) {
            release(-1);
            return;
        }
        CUTOFF.schedule(() -> release(ticket), stages.cutoffNanos(), TimeUnit.NANOSECONDS);
        // Windows timers run late by up to 15.6 ms
        victim.scheduler().buildTask(() -> release(ticket)).delay(TaskSchedule.tick(1)).schedule();
    }

    // -1: whatever is armed
    private void release(long ticket) {
        synchronized (this) {
            if (armed.isEmpty() || ticket != -1 && ticket != epoch) return;
            List<Held> batch = new ArrayList<>(armed);
            armed.clear();
            armedHit = false;
            epoch++;
            deliver(batch); // under the lock, so a send racing the release can't overtake it
        }
    }

    // Hypixel's tick order (2026-12-06): the attack, the tick's transaction, the tracker (others, then the victim's
    // own), then the victim's health
    private List<Held> staged(List<Held> hit, @Nullable PingPacket ping) {
        List<Held> attack = new ArrayList<>();
        List<Held> others = new ArrayList<>();
        List<Held> own = new ArrayList<>();
        List<Held> health = new ArrayList<>();
        for (Held held : hit) {
            ServerPacket p = held.to() == victim && held.packet() != null
                    ? SendablePacket.extractServerPacket(ConnectionState.PLAY, held.packet()) : null;
            int tracked = trackedEntity(p);
            if (p instanceof UpdateHealthPacket) health.add(held);
            else if (tracked == victim.getEntityId()) own.add(held);
            else if (tracked != -1) others.add(held);
            else attack.add(held);
        }
        if (ping != null) attack.add(new Held(victim, ping, null));
        attack.addAll(others);
        attack.addAll(own);
        attack.addAll(health);
        return attack;
    }

    private static int trackedEntity(@Nullable ServerPacket p) {
        if (p instanceof EntityMetaDataPacket m) return m.entityId();
        if (p instanceof EntityAttributesPacket a) return a.entityId();
        return -1;
    }

    private static void deliver(List<Held> batch) {
        for (Held held : batch) {
            if (held.send() != null) {
                held.send().run();
                continue;
            }
            if (held.packet() instanceof PingPacket ping) held.to().tickPing().sent(ping.id());
            held.to().getPlayerConnection().sendPacket(held.packet());
        }
    }
}
