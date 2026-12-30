package io.github.term4.polyp.platform.player;

import net.minestom.server.MinecraftServer;
import net.minestom.server.network.packet.client.ClientPacket;
import org.jetbrains.annotations.NotNull;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

/** A {@link PolypPlayer}'s packets as they arrive, ahead of the tick that handles them ({@link PlayListeners}). */
public final class InboundPackets {

    @FunctionalInterface
    public interface Filter {
        /**
         * False drops {@code packet}. Runs on the connection's read thread: no world or entity changes here. A packet
         * put back through {@code addPacketToQueue} is seen again; keep-alive answers never are.
         */
        boolean admit(@NotNull PolypPlayer player, @NotNull ClientPacket packet);
    }

    private static final List<Filter> FILTERS = new CopyOnWriteArrayList<>();

    private InboundPackets() {}

    /** Asked in the order added, until one drops the packet. Returns the removal handle. */
    public static @NotNull Runnable filter(@NotNull Filter filter) {
        FILTERS.add(filter);
        return () -> FILTERS.remove(filter);
    }

    static boolean admit(PolypPlayer player, ClientPacket packet) {
        for (Filter filter : FILTERS) {
            try {
                if (!filter.admit(player, packet)) return false;
            } catch (Exception e) { // thrown on, it would end the read thread and the connection
                MinecraftServer.getExceptionManager().handleException(e);
            }
        }
        return true;
    }
}
