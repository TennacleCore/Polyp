package io.github.term4.polyp.platform.player;

import net.minestom.server.entity.Player;
import net.minestom.server.network.ConnectionState;
import net.minestom.server.network.packet.server.SendablePacket;
import net.minestom.server.network.packet.server.ServerPacket;
import net.minestom.server.network.packet.server.play.DamageEventPacket;
import net.minestom.server.network.packet.server.play.EntityAnimationPacket;
import net.minestom.server.network.packet.server.play.EntityAttributesPacket;
import net.minestom.server.network.packet.server.play.EntityMetaDataPacket;
import net.minestom.server.network.packet.server.play.EntityStatusPacket;
import net.minestom.server.network.packet.server.play.EntityVelocityPacket;
import net.minestom.server.network.packet.server.common.PingPacket;
import net.minestom.server.network.packet.server.play.UpdateHealthPacket;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * One hit's packets, gathered per recipient and handed to each one's {@link Outbox} under a {@link PacketDelay}. With
 * {@link PacketDelay.Rule#NEXT_PACKET} viewers see the hurt flash and crits at once. What the victim is sent next
 * waits behind the hit.
 */
public final class HitHold {

    private static final ThreadLocal<HitHold> OPEN = new ThreadLocal<>();

    private record Share(@NotNull PolypPlayer to, @NotNull Outbox.Held held) {}

    private final PolypPlayer victim;
    private final List<Share> opening = new ArrayList<>();
    private @Nullable PacketDelay delay;
    private boolean spoiled;
    private boolean dropOwnVelocity;

    HitHold(PolypPlayer victim) {
        this.victim = victim;
    }

    /**
     * Runs {@code hit} with its packets held under {@code delay}. Inside a hold already open for {@code victim}, it
     * joins that one.
     */
    public static void hold(@NotNull PolypPlayer victim, @NotNull PacketDelay delay, @NotNull Runnable hit) {
        if (OPEN.get() == victim.hitHold()) {
            hit.run();
            return;
        }
        Scope scope = open(victim, delay);
        try {
            scope.run(hit);
        } finally {
            scope.close();
        }
    }

    /** A hit landed in steps: only what its {@link Scope#run steps} send is held, and {@link Scope#close} seals it. */
    public static @NotNull Scope open(@NotNull PolypPlayer victim, @NotNull PacketDelay delay) {
        return new Scope(victim.hitHold(), delay);
    }

    // a blast: the explosion packet goes out between the damage and the push, ahead of the hold (2026-12-13)
    public static final class Scope {
        private final HitHold hold;
        private boolean closed;

        private Scope(HitHold hold, PacketDelay delay) {
            this.hold = hold;
            hold.delay = delay;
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
            hold.seal();
        }
    }

    /** Whether a hit on {@code victim} is being held right now. */
    public static boolean holding(@NotNull Player victim) {
        HitHold hold = OPEN.get();
        return hold != null && hold.victim == victim && !hold.spoiled;
    }

    /**
     * Runs {@code broadcast} without {@code player}'s own velocity packet, {@code exact} (the exact 1.8 short) waiting
     * in its place. {@code false}: nothing of theirs waits, and neither ran.
     */
    public static boolean replaceOwnVelocity(@NotNull Player player, @NotNull Runnable broadcast, @NotNull Runnable exact) {
        if (holding(player)) {
            HitHold hold = OPEN.get();
            hold.dropOwnVelocity = true;
            broadcast.run();
            hold.opening.add(new Share(hold.victim, new Outbox.Held(null, exact, EntityVelocityPacket.class)));
            return true;
        }
        if (!(player instanceof PolypPlayer op) || op.packetDelay() == null) return false;
        op.outbox().replaceOwnVelocity(op.packetDelay(), broadcast, exact);
        return true;
    }

    /** {@code true} when {@code packet} for {@code to} joined the open hold instead of leaving now. */
    static boolean capture(@NotNull PolypPlayer to, @NotNull SendablePacket packet) {
        HitHold hold = OPEN.get();
        if (hold == null || hold.spoiled) return to.outbox().takes(packet);
        ServerPacket p = SendablePacket.extractServerPacket(ConnectionState.PLAY, packet);
        if (to == hold.victim) {
            if (Outbox.endsHit(p)) {
                // the hit became a death or a teleport: what it held goes first, then everything as it comes
                hold.spoiled = true;
                hold.shares().forEach((player, share) -> player.outbox().passAll(share));
                return to.outbox().takes(packet);
            }
            if (hold.dropOwnVelocity && p instanceof EntityVelocityPacket v && v.entityId() == to.getEntityId()) return true;
        } else if (hold.delay.rule() == PacketDelay.Rule.NEXT_PACKET && flash(hold.victim, p)) {
            return to.outbox().takes(packet);
        }
        hold.opening.add(new Share(to, new Outbox.Held(packet)));
        return true;
    }

    // what viewers see the moment the hit lands
    private static boolean flash(Player victim, ServerPacket p) {
        int id = victim.getEntityId();
        return hurt(victim, p) || p instanceof EntityAnimationPacket a && a.entityId() == id;
    }

    private static boolean hurt(Player victim, @Nullable ServerPacket p) {
        int id = victim.getEntityId();
        return p instanceof DamageEventPacket d && d.targetEntityId() == id
                || p instanceof EntityStatusPacket s && s.entityId() == id && s.status() == 2;
    }

    // 1.8's order; Minestom sends the hurt sound ahead of the hurt
    private List<Outbox.Held> hurtFirst(List<Outbox.Held> share) {
        List<Outbox.Held> out = new ArrayList<>(share);
        out.sort(Comparator.comparing(held -> !hurt(victim, held.packet() == null ? null
                : SendablePacket.extractServerPacket(ConnectionState.PLAY, held.packet()))));
        return out;
    }

    private Map<PolypPlayer, List<Outbox.Held>> shares() {
        Map<PolypPlayer, List<Outbox.Held>> shares = new LinkedHashMap<>();
        for (Share share : opening) shares.computeIfAbsent(share.to(), to -> new ArrayList<>()).add(share.held());
        opening.clear();
        return shares;
    }

    private void seal() {
        Map<PolypPlayer, List<Outbox.Held>> shares = shares();
        spoiled = false;
        dropOwnVelocity = false;
        shares.forEach((to, share) -> {
            boolean own = to == victim;
            to.outbox().offer(own ? staged(share, to.tickPing().claim()) : hurtFirst(share), delay, own);
        });
    }

    // Hypixel's tick order (2026-12-06): the attack, the tick's transaction, the tracker (others, then the victim's
    // own), then the victim's health
    private List<Outbox.Held> staged(List<Outbox.Held> hit, @Nullable PingPacket ping) {
        List<Outbox.Held> attack = new ArrayList<>();
        List<Outbox.Held> others = new ArrayList<>();
        List<Outbox.Held> own = new ArrayList<>();
        List<Outbox.Held> health = new ArrayList<>();
        for (Outbox.Held held : hit) {
            ServerPacket p = held.packet() != null
                    ? SendablePacket.extractServerPacket(ConnectionState.PLAY, held.packet()) : null;
            int tracked = trackedEntity(p);
            if (p instanceof UpdateHealthPacket) health.add(held);
            else if (tracked == victim.getEntityId()) own.add(held);
            else if (tracked != -1) others.add(held);
            else attack.add(held);
        }
        if (ping != null) attack.add(new Outbox.Held(ping));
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
}
