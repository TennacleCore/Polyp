package io.github.term4.polyp.platform.player;

import net.minestom.server.MinecraftServer;
import net.minestom.server.network.packet.server.play.PlayerInfoUpdatePacket;
import net.minestom.server.timer.TaskSchedule;
import net.minestom.server.utils.PacketSendingUtils;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.Iterator;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;

/** Tab-list pings held for {@link PlayerConfig#latencyInterval} and sent in one packet, where Minestom broadcasts each answer. */
final class LatencyBatch {

    private static final Set<PolypPlayer> PENDING = ConcurrentHashMap.newKeySet();
    private static final AtomicBoolean RUNNING = new AtomicBoolean();
    private static long tick;

    private LatencyBatch() {}

    static void add(PolypPlayer player) {
        PENDING.add(player);
        if (RUNNING.compareAndSet(false, true)) {
            MinecraftServer.getSchedulerManager().scheduleTask(LatencyBatch::deliver, TaskSchedule.nextTick(), TaskSchedule.tick(1));
        }
    }

    private static void deliver() {
        tick++;
        if (PENDING.isEmpty()) return;
        List<PlayerInfoUpdatePacket.Entry> due = new ArrayList<>();
        for (Iterator<PolypPlayer> it = PENDING.iterator(); it.hasNext(); ) {
            PolypPlayer p = it.next();
            Integer interval = p.latencyInterval();
            if (interval != null && interval > 1 && tick % interval != 0) continue;
            it.remove();
            // the wire carries the id and the ping alone
            if (p.isOnline()) due.add(new PlayerInfoUpdatePacket.Entry(p.getUuid(), p.getUsername(), List.of(), true,
                    p.getLatency(), p.getGameMode(), null, null, 0, true));
        }
        if (!due.isEmpty()) {
            PacketSendingUtils.broadcastPlayPacket(
                    new PlayerInfoUpdatePacket(EnumSet.of(PlayerInfoUpdatePacket.Action.UPDATE_LATENCY), due));
        }
    }
}
