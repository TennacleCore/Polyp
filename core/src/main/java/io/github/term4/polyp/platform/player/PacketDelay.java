package io.github.term4.polyp.platform.player;

import io.github.term4.polyp.config.FieldFns;
import io.github.term4.polyp.config.KeySet;
import net.kyori.adventure.key.Key;
import net.minestom.server.property.ServerProperties;
import net.minestom.server.network.packet.server.ServerPacket;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.Locale;
import java.util.concurrent.TimeUnit;

/**
 * How a player's outgoing packets wait for that player's next packet. On {@link PlayerConfig#packetDelay} it covers
 * all they are sent, on {@code DamageConfig.hitHold} what a hit sends. {@code packets} picks by {@link #key}; one it
 * leaves out overtakes those waiting. Nothing waits longer than {@code timeoutMs}, or at {@link #NEXT_TICK} past the
 * next tick's start on the clock that ticks the player.
 */
public record PacketDelay(@NotNull Rule rule, @NotNull KeySet packets, int timeoutMs) {

    public enum Rule {
        /**
         * Only while an earlier send is unacknowledged: Nagle's algorithm, which 1.7 servers leave on
         * ({@code TCP_NODELAY} false) and 1.8 turned off. The player's next packet acknowledges, or the timeout; after
         * a timeout nothing waits until the player is heard again. A full TCP segment waiting sends them all.
         */
        UNACKNOWLEDGED,
        /** Always. With {@link TickPing} on, a player not heard from for the timeout gets it at once. */
        NEXT_PACKET
    }

    public static final int NEXT_TICK = 0;
    private static final int DELAYED_ACK_MS = 40; // Linux's

    /** 1.7's: a tick's first packet leaves at once, the rest follow the player's next. */
    public static final PacketDelay NAGLE = new PacketDelay(Rule.UNACKNOWLEDGED, KeySet.ALL, DELAYED_ACK_MS);
    public static final PacketDelay NEXT_PACKET = new PacketDelay(Rule.NEXT_PACKET, KeySet.ALL, DELAYED_ACK_MS);

    private static final Key BATCHED = Key.key("polyp", "batched");
    private static final ClassValue<Key> KEYS = new ClassValue<>() {
        @Override
        protected Key computeValue(Class<?> type) {
            String name = type.getSimpleName();
            if (name.endsWith("Packet")) name = name.substring(0, name.length() - "Packet".length());
            return Key.key(name.replaceAll("(?<=[a-z0-9])(?=[A-Z])", "_").toLowerCase(Locale.ROOT));
        }
    };

    public PacketDelay {
        if (timeoutMs < 0) throw new IllegalArgumentException("timeoutMs must not be negative: " + timeoutMs);
    }

    /** The class name in snake case: {@code EntityVelocityPacket} is {@code entity_velocity}. */
    public static @NotNull Key key(@NotNull Class<? extends ServerPacket> packet) {
        return KEYS.get(packet);
    }

    public @NotNull PacketDelay packets(@NotNull KeySet packets) {
        return new PacketDelay(rule, packets, timeoutMs);
    }

    @SafeVarargs
    public final @NotNull PacketDelay only(@NotNull Class<? extends ServerPacket>... packets) {
        return packets(KeySet.only(keys(packets)));
    }

    @SafeVarargs
    public final @NotNull PacketDelay except(@NotNull Class<? extends ServerPacket>... packets) {
        return packets(KeySet.except(keys(packets)));
    }

    public @NotNull PacketDelay timeout(int ms) {
        if (ms <= 0) throw new IllegalArgumentException("timeout must be positive: " + ms);
        return new PacketDelay(rule, packets, ms);
    }

    /** {@link #NEXT_TICK} in place of a timeout: follows the tick rate. */
    public @NotNull PacketDelay nextTick() {
        return new PacketDelay(rule, packets, NEXT_TICK);
    }

    private static Key[] keys(Class<? extends ServerPacket>[] packets) {
        Key[] out = new Key[packets.length];
        for (int i = 0; i < out.length; i++) out[i] = key(packets[i]);
        return out;
    }

    // null: already framed, its contents unknown
    boolean admits(@Nullable ServerPacket packet) {
        return packets == KeySet.ALL || packets.admits(packet == null ? BATCHED : key(packet.getClass()));
    }

    boolean admits(@NotNull Class<? extends ServerPacket> packet) {
        return packets.admits(key(packet));
    }

    /** {@code only()} with nothing listed: no delay at all, the switch a path edit can reach. */
    public boolean holdsNothing() {
        return packets instanceof KeySet.Listed listed && !listed.except() && listed.keys().isEmpty();
    }

    boolean endsWithTick() {
        return timeoutMs == NEXT_TICK;
    }

    long timeoutNanos() {
        return endsWithTick() ? TimeUnit.SECONDS.toNanos(1) / ServerProperties.SERVER_TICKS_PER_SECOND.get()
                : TimeUnit.MILLISECONDS.toNanos(timeoutMs);
    }

    public static void registerFactories() {
        FieldFns.register(PacketDelay.class, "nagle", "1.7's: waits only while an earlier send is unacknowledged", args -> NAGLE);
        FieldFns.register(PacketDelay.class, "next_packet", "always waits for the player's next packet", args -> NEXT_PACKET);
        FieldFns.registerMutation(PacketDelay.class, "only(packet...)", "just the listed packets wait",
                (base, args) -> base(base).packets(KeySet.only(listed(args))));
        FieldFns.registerMutation(PacketDelay.class, "except(packet...)", "the listed packets never wait",
                (base, args) -> base(base).packets(KeySet.except(listed(args))));
        FieldFns.registerMutation(PacketDelay.class, "timeout(ms)", "the longest wait",
                (base, args) -> base(base).timeout(args.arity(1).integer(0)));
        FieldFns.registerMutation(PacketDelay.class, "next_tick()", "wait until the next tick at the longest",
                (base, args) -> {
                    args.arity(0);
                    return base(base).nextTick();
                });
    }

    private static PacketDelay base(@Nullable PacketDelay inherited) {
        return inherited != null ? inherited : NAGLE;
    }

    private static Key[] listed(FieldFns.Args args) {
        Key[] out = new Key[args.size()];
        for (int i = 0; i < out.length; i++) out[i] = args.key(i);
        return out;
    }
}
