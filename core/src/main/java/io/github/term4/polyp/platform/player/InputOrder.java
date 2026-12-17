package io.github.term4.polyp.platform.player;

import io.github.term4.polyp.Polyp;
import io.github.term4.polyp.world.MechanicsWorld;
import net.minestom.server.MinecraftServer;
import net.minestom.server.entity.Player;
import net.minestom.server.network.packet.client.ClientPacket;
import net.minestom.server.timer.TaskSchedule;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.ToIntFunction;

/**
 * When a player's queued packets are handled each tick, and in what order. {@code rank} sorts one tick's batch,
 * lower first, arrival order kept within a rank; {@code null} = arrival order.
 */
public record InputOrder(@NotNull Drain drain, @Nullable ToIntFunction<ClientPacket> rank) {

    public enum Drain {
        /** Before any world task or entity, as both vanillas run the network before the world. */
        TICK_START,
        /** Inside the player's own update, among the entities (Minestom). */
        PLAYER_UPDATE
    }

    /** Arrival order at the top of the tick. */
    public static final InputOrder VANILLA = new InputOrder(Drain.TICK_START, null);
    /** Arrival order in the player's update. */
    public static final InputOrder MINESTOM = new InputOrder(Drain.PLAYER_UPDATE, null);

    private static final AtomicBoolean INSTALLED = new AtomicBoolean();
    private static long serverTick;

    public @NotNull InputOrder ranked(@Nullable ToIntFunction<ClientPacket> rank) {
        return new InputOrder(drain, rank);
    }

    /** {@code kinds} after everything else in their tick. */
    @SafeVarargs
    public final @NotNull InputOrder last(@NotNull Class<? extends ClientPacket>... kinds) {
        List<Class<? extends ClientPacket>> list = List.of(kinds);
        return ranked(p -> matches(list, p) ? 1 : 0);
    }

    /** {@code kinds} before everything else in their tick. */
    @SafeVarargs
    public final @NotNull InputOrder first(@NotNull Class<? extends ClientPacket>... kinds) {
        List<Class<? extends ClientPacket>> list = List.of(kinds);
        return ranked(p -> matches(list, p) ? 0 : 1);
    }

    private static boolean matches(List<Class<? extends ClientPacket>> kinds, ClientPacket packet) {
        for (Class<? extends ClientPacket> kind : kinds) if (kind.isInstance(packet)) return true;
        return false;
    }

    public static void registerFactories() {
        io.github.term4.polyp.config.FieldFns.register(InputOrder.class, "vanilla", "arrival order, top of the tick", args -> VANILLA);
        io.github.term4.polyp.config.FieldFns.register(InputOrder.class, "minestom", "arrival order, in the player's update", args -> MINESTOM);
    }

    /** Called by {@code Polyp.init()} when installPlayerProvider is on. */
    public static void install(Polyp polyp) {
        if (!INSTALLED.compareAndSet(false, true)) return;
        MinecraftServer.getSchedulerManager().buildTask(InputOrder::drainAll).repeat(TaskSchedule.tick(1)).schedule();
    }

    static long serverTick() {
        return serverTick;
    }

    // the global scheduler's tick-start pass runs before Minestom ticks any instance; a shard on its own clock
    // drains its players itself (Archipelago Domain)
    private static void drainAll() {
        serverTick++;
        for (Player p : MinecraftServer.getConnectionManager().getOnlinePlayers()) {
            if (!(p instanceof PolypPlayer op)) continue;
            if (!MechanicsWorld.externallyTicked(op)) op.outbox().tickStarted();
            InputOrder order = op.inputOrder();
            if (order == null || order.drain() != Drain.TICK_START) continue;
            if (MechanicsWorld.externallyTicked(op) || op.getInstance() == null || op.isRemoved()) continue;
            op.drainAtTickStart();
        }
    }
}
