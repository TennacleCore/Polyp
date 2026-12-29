package io.github.term4.polyp.world;

import io.github.term4.polyp.util.tick.TickPhase;
import io.github.term4.polyp.util.tick.TickSystem;
import net.minestom.server.coordinate.BlockVec;
import net.minestom.server.coordinate.Point;
import org.jetbrains.annotations.NotNull;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.BiConsumer;

/** Scheduled block ticks on each world's own clock, vanilla's tick list: a cell waits once, however often it is asked. */
public final class BlockTicks {

    private static final class Schedule {
        long now;
        final TreeMap<Long, LinkedHashSet<BlockVec>> due = new TreeMap<>();
        final Set<BlockVec> pending = new HashSet<>();

        synchronized void add(BlockVec pos, int delay) {
            if (!pending.add(pos)) return;
            due.computeIfAbsent(now + Math.max(1, delay), k -> new LinkedHashSet<>()).add(pos);
        }

        synchronized List<BlockVec> advance() {
            ++now;
            List<BlockVec> out = new ArrayList<>();
            while (!due.isEmpty() && due.firstKey() <= now) out.addAll(due.pollFirstEntry().getValue());
            pending.removeAll(out);
            return out;
        }
    }

    private final BiConsumer<MechanicsWorld, BlockVec> onTick;
    private final Map<MechanicsWorld, Schedule> schedules = new ConcurrentHashMap<>();
    private final Set<MechanicsWorld> ownClock = ConcurrentHashMap.newKeySet();
    private final TickSystem.Registration ticker;

    /** {@code onTick} runs for each due cell whose chunk is loaded. */
    public BlockTicks(@NotNull BiConsumer<MechanicsWorld, BlockVec> onTick) {
        this.onTick = onTick;
        this.ticker = TickSystem.register(TickPhase.DEFAULT, ctx -> tick(ctx.world(), ctx.external()));
    }

    /** Ticks {@code pos} in {@code delay} ticks, unless it already waits. */
    public void schedule(@NotNull MechanicsWorld world, @NotNull Point pos, int delay) {
        if (world.destroyed() || world.outsideHeight(pos)) return;
        schedules.computeIfAbsent(world, w -> new Schedule()).add(pos.asBlockVec(), delay);
    }

    /** Whether anything is kept for {@code world}: a waiting tick, or its own clock. */
    public boolean tracks(@NotNull MechanicsWorld world) {
        return schedules.containsKey(world) || ownClock.contains(world);
    }

    public void cancel() {
        ticker.cancel();
        schedules.clear();
        ownClock.clear();
    }

    // a world on its own clock ticks itself; the instance's pass carries every other world riding that instance
    // (a game's shard on the server clock schedules under itself and would otherwise never advance)
    // a destroyed world never ticks again, so the instance pass is where its state goes
    private void tick(MechanicsWorld world, boolean external) {
        if (external) ownClock.add(world);
        tick(world);
        if (external) return;
        ownClock.removeIf(MechanicsWorld::destroyed);
        for (MechanicsWorld other : schedules.keySet()) {
            if (other.destroyed()) schedules.remove(other);
            else if (other != world && other.instance() == world.instance() && !ownClock.contains(other)) tick(other);
        }
    }

    private void tick(MechanicsWorld world) {
        Schedule schedule = schedules.get(world);
        if (schedule == null) return;
        for (BlockVec pos : schedule.advance()) {
            if (world.isChunkLoaded(pos)) onTick.accept(world, pos);
        }
    }
}
