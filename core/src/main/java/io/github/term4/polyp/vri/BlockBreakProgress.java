package io.github.term4.polyp.vri;

import io.github.term4.polyp.mechanics.blocks.DigTime;
import io.github.term4.polyp.tracking.ClientInfoTracker;
import io.github.term4.polyp.tracking.ClientVersion;
import io.github.term4.polyp.world.MechanicsWorld;
import io.github.term4.polyp.vri.VriConfig;
import io.github.term4.polyp.world.WorldPolicy;
import io.github.term4.polyp.util.tick.TickContext;
import io.github.term4.polyp.util.tick.TickPhase;
import io.github.term4.polyp.util.tick.TickSystem;
import net.minestom.server.coordinate.BlockVec;
import net.minestom.server.coordinate.Pos;
import net.minestom.server.entity.Player;
import net.minestom.server.instance.Chunk;
import net.minestom.server.event.Event;
import net.minestom.server.event.EventNode;
import net.minestom.server.event.player.PlayerCancelDiggingEvent;
import net.minestom.server.event.player.PlayerChangeDiggingDirectionEvent;
import net.minestom.server.event.player.PlayerDisconnectEvent;
import net.minestom.server.event.player.PlayerFinishDiggingEvent;
import net.minestom.server.event.player.PlayerStartDiggingEvent;
import net.minestom.server.instance.Instance;
import net.minestom.server.instance.block.Block;
import net.minestom.server.instance.block.BlockFace;
import net.minestom.server.network.packet.server.play.BlockBreakAnimationPacket;
import net.minestom.server.network.packet.server.play.WorldEventPacket;
import net.minestom.server.utils.PacketSendingUtils;
import org.jetbrains.annotations.NotNull;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Broadcasts block-break progress (the crack overlay) - Minestom never sends {@link BlockBreakAnimationPacket}.
 * 26.3+ clients also get vanilla's per-tick dig event (hit sound every 4th tick, chips otherwise), the miner included:
 * from 26.3 the client plays only the first hit itself.
 * Vanilla shape ({@code ServerLevel.destroyBlockProgress}): stage {@code (int)(progress*10)}, 32-block range, miner
 * excluded (it predicts its own cracks), re-sent on stage change, {@code -1} clears on finish/abort/block-gone.
 * Progress recomputes from {@link DigTime#ticks} each tick, so tool swaps track like vanilla.
 */
public final class BlockBreakProgress {

    // TODO: Look into pausing / otherwise handling the use item while breaking "bug" that occurs even in vanilla 1.8 / 1.7.
    /** Vanilla broadcast range (squared): 32 blocks. */
    private static final double RANGE_SQ = 1024.0;
    private static final double EVENT_RANGE_SQ = 4096.0;
    private static final byte CLEAR_STAGE = -1;
    private static final int DIG_CHIPS = 2019, DIG_HIT = 2020;

    private record Dig(Instance instance, BlockVec pos, BlockFace face, long startTick, byte lastStage) {
        Dig withFace(BlockFace face) { return new Dig(instance, pos, face, startTick, lastStage); }
    }

    private final Map<UUID, Dig> digs = new ConcurrentHashMap<>();
    private final ClientInfoTracker clients;
    private static final AtomicBoolean TICK_HOOK = new AtomicBoolean();
    private static final AtomicReference<BlockBreakProgress> LIVE = new AtomicReference<>();

    private BlockBreakProgress(ClientInfoTracker clients) { this.clients = clients; }

    public static void install(EventNode<@NotNull Event> node, Vri vri) {
        var feature = new BlockBreakProgress(vri.polyp().clientInfo());
        node.addListener(PlayerStartDiggingEvent.class, e -> {
            if (VriConfig.on(vri.configFor(e.getPlayer()).blockBreakProgress, e.getPlayer())) {
                feature.start(e.getPlayer(), e.getInstance(), e.getBlockPosition(), e.getBlockFace());
            }
        });
        node.addListener(PlayerChangeDiggingDirectionEvent.class,
                e -> feature.digs.computeIfPresent(e.getPlayer().getUuid(), (id, dig) -> dig.withFace(e.getBlockFace())));
        node.addListener(PlayerCancelDiggingEvent.class, e -> feature.clear(e.getPlayer()));
        node.addListener(PlayerFinishDiggingEvent.class, e -> feature.clear(e.getPlayer()));
        node.addListener(PlayerDisconnectEvent.class, e -> feature.clear(e.getPlayer()));
        // a dig follows its MINER's pass: it starts, ticks and clears on whichever thread owns the miner.
        // Registered once for the JVM (TickSystem has no removal); the live feature is the installed one.
        LIVE.set(feature);
        vri.onUninstall(() -> LIVE.compareAndSet(feature, null));
        if (TICK_HOOK.compareAndSet(false, true)) {
            TickSystem.register(TickPhase.DEFAULT, ctx -> {
                BlockBreakProgress live = LIVE.get();
                if (live != null) live.tick(ctx);
            });
        }
    }

    /** Only fired for non-instant breaks, so every tracked dig needs the overlay. */
    private void start(Player miner, Instance instance, BlockVec pos, BlockFace face) {
        Dig previous = digs.get(miner.getUuid());
        if (previous != null && !previous.pos().equals(pos)) broadcast(miner, previous, CLEAR_STAGE);
        Dig dig = new Dig(instance, pos, face, TickSystem.tick(miner), CLEAR_STAGE);
        digs.put(miner.getUuid(), update(miner, dig));
    }

    private void clear(Player miner) {
        Dig dig = digs.remove(miner.getUuid());
        if (dig != null) broadcast(miner, dig, CLEAR_STAGE);
    }

    private void tick(TickContext ctx) {
        for (Map.Entry<UUID, Dig> entry : digs.entrySet()) {
            Dig dig = entry.getValue();
            if (dig.instance() != ctx.instance()) continue;
            Player miner = ctx.instance().getPlayerByUuid(entry.getKey());
            if (miner == null) { digs.remove(entry.getKey()); continue; } // left the dig's instance
            if (!ctx.owns(miner)) continue;
            // the MINER's world: an overlay block over base air reads AIR instance-wide, killing the dig.
            // negative elapsed = a stamp from another clock (mid-dig shard transfer), and the client already resynced
            if (MechanicsWorld.viewed(miner).getBlock(dig.pos()).air() || TickSystem.tick(miner) < dig.startTick()) {
                digs.remove(entry.getKey());
                broadcast(miner, dig, CLEAR_STAGE);
                continue;
            }
            entry.setValue(update(miner, dig));
            digEvent(miner, dig);
        }
    }

    // vanilla ServerPlayerGameMode.tick: while progress is in [0, 1]
    private void digEvent(Player miner, Dig dig) {
        int breakTicks = DigTime.ticks(MechanicsWorld.viewed(miner).getBlock(dig.pos()), miner);
        long ticksSpent = TickSystem.tick(miner) - dig.startTick();
        if (breakTicks != DigTime.UNBREAKABLE && ticksSpent + 1 > breakTicks) return;
        Chunk chunk = dig.instance().getChunkAt(dig.pos());
        if (chunk == null) return;
        var minerWorld = MechanicsWorld.viewed(miner);
        PacketSendingUtils.sendGroupedPacket(chunk.getViewers(),
                new WorldEventPacket(ticksSpent % 4 == 0 ? DIG_HIT : DIG_CHIPS, dig.pos(), dig.face().ordinal(), false), viewer -> {
                    if (clients.protocolOrAssumed(viewer) < ClientVersion.SERVER_DIG_EFFECTS_PROTOCOL) return false;
                    if (!WorldPolicy.seesBlocks(viewer, minerWorld)) return false;
                    return viewer.getPosition().distanceSquared(dig.pos()) < EVENT_RANGE_SQ;
                });
    }

    private Dig update(Player miner, Dig dig) {
        byte stage = stage(miner, dig);
        if (stage == dig.lastStage()) return dig;
        broadcast(miner, dig, stage);
        return new Dig(dig.instance(), dig.pos(), dig.face(), dig.startTick(), stage);
    }

    private static byte stage(Player miner, Dig dig) {
        Block block = MechanicsWorld.viewed(miner).getBlock(dig.pos()); // an overlay block cracks at its own speed
        int breakTicks = DigTime.ticks(block, miner);
        if (breakTicks == DigTime.UNBREAKABLE) return 0;
        long ticksSpent = TickSystem.tick(miner) - dig.startTick();
        // vanilla: destroyProgress * (ticks+1), stage = progress*10, unclamped (out-of-range clears client-side)
        return (byte) ((ticksSpent + 1) * 10 / Math.max(1, breakTicks));
    }

    private static void broadcast(Player miner, Dig dig, byte stage) {
        Chunk chunk = dig.instance().getChunkAt(dig.pos());
        if (chunk == null) return;
        var minerWorld = MechanicsWorld.viewed(miner);
        PacketSendingUtils.sendGroupedPacket(chunk.getViewers(),
                new BlockBreakAnimationPacket(miner.getEntityId(), dig.pos(), stage), viewer -> {
                    if (viewer == miner) return false;
                    if (!WorldPolicy.seesBlocks(viewer, minerWorld)) return false; // cracks on a block you don't see
                    Pos at = viewer.getPosition();
                    double dx = dig.pos().x() - at.x(), dy = dig.pos().y() - at.y(), dz = dig.pos().z() - at.z();
                    return dx * dx + dy * dy + dz * dz < RANGE_SQ;
                });
    }
}
