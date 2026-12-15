package io.github.term4.polyp.mechanics.blocks;

import io.github.term4.polyp.MechanicsKeys;
import io.github.term4.polyp.Polyp;
import io.github.term4.polyp.ScopedSystem;
import io.github.term4.polyp.mechanics.blocks.BlocksConfig.ChestPlacement;
import io.github.term4.polyp.mechanics.blocks.BlocksConfigResolver.BlocksContext;
import io.github.term4.polyp.world.MechanicsWorld;
import net.minestom.server.MinecraftServer;
import net.minestom.server.event.EventFilter;
import net.minestom.server.event.EventListener;
import net.minestom.server.event.EventNode;
import net.minestom.server.coordinate.BlockVec;
import net.minestom.server.entity.Player;
import net.minestom.server.event.player.PlayerBlockBreakEvent;
import net.minestom.server.event.player.PlayerBlockPlaceEvent;
import net.minestom.server.event.player.PlayerDisconnectEvent;
import net.minestom.server.event.player.PlayerFinishDiggingEvent;
import net.minestom.server.event.player.PlayerPacketEvent;
import net.minestom.server.event.player.PlayerTickEvent;
import net.minestom.server.instance.block.BlockFace;
import net.minestom.server.network.packet.client.play.ClientPlayerActionPacket;
import net.minestom.server.utils.block.BlockBreakCalculation;
import io.github.term4.polyp.util.tick.TickSystem;
import net.minestom.server.event.trait.PlayerEvent;
import net.minestom.server.instance.block.Block;
import net.minestom.server.instance.block.BlockManager;
import net.minestom.server.instance.block.rule.BlockPlacementRule;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.WeakHashMap;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Block placement by era, resolved per WORLD. Install after the app's own placement rules: the chest rule
 * registered by then is what {@link ChestPlacement#MODERN} runs; {@link ChestPlacement#LEGACY} takes the slot.
 */
public final class BlocksSystem extends ScopedSystem<BlocksConfig> {

    private static final List<Block> CHESTS = List.of(Block.CHEST, Block.TRAPPED_CHEST);

    private record Dig(BlockVec pos, long startTick) {}

    private record Late(MechanicsWorld world, BlockVec pos, long startTick, BlockFace face) {}

    private final EventNode<@NotNull PlayerEvent> node;
    // the last START, kept through aborts and breaks as PlayerInteractManager keeps it
    private final Map<UUID, Dig> digs = new ConcurrentHashMap<>();
    private final Map<UUID, BlockVec> finishing = new ConcurrentHashMap<>();
    private final Map<UUID, Late> late = new ConcurrentHashMap<>();
    private static final Set<PlayerBlockBreakEvent> TIMED = Collections.synchronizedSet(Collections.newSetFromMap(new WeakHashMap<>()));

    private BlocksSystem(Polyp polyp, BlocksConfig config) {
        super(polyp, MechanicsKeys.BLOCKS, config);
        node = EventNode.type("polyp:blocks", EventFilter.PLAYER);
        node.addListener(PlayerBlockPlaceEvent.class, this::onPlace);
        // from the packet: a START on air counts (vanilla), and routers fire no start event for one
        node.addListener(EventListener.builder(PlayerPacketEvent.class).ignoreCancelled(false).handler(e -> {
            if (e.getPacket() instanceof ClientPlayerActionPacket p && p.status() == ClientPlayerActionPacket.Status.STARTED_DIGGING) {
                digs.put(e.getPlayer().getUuid(), new Dig(p.blockPosition().asBlockVec(), TickSystem.tick(e.getPlayer())));
            }
        }).build());
        node.addListener(PlayerFinishDiggingEvent.class, e -> finishing.put(e.getPlayer().getUuid(), e.getBlockPosition()));
        node.addListener(PlayerBlockBreakEvent.class, this::onBreak);
        node.addListener(PlayerTickEvent.class, e -> tickLate(e.getPlayer()));
        node.addListener(PlayerDisconnectEvent.class, e -> forget(e.getPlayer()));
        TickSystem.onClockChange(e -> { if (e instanceof Player p) forget(p); });
    }

    private void forget(Player player) {
        digs.remove(player.getUuid());
        finishing.remove(player.getUuid());
        late.remove(player.getUuid());
    }

    public static BlocksSystem install(Polyp polyp) {
        return install(polyp, BlocksConfig.builder().build());
    }

    public static BlocksSystem install(Polyp polyp, BlocksConfig config) {
        BlocksSystem system = polyp.installModule(new BlocksSystem(polyp, config));
        BlockManager manager = MinecraftServer.getBlockManager();
        for (Block chest : CHESTS) {
            BlockPlacementRule previous = manager.getBlockPlacementRule(chest);
            if (previous instanceof ChestPlacementRule ours) previous = ours.modern; // a re-install
            manager.registerBlockPlacementRule(new ChestPlacementRule(chest, previous, system::chestPlacementOf));
        }
        return system;
    }

    @Override
    public EventNode<@NotNull PlayerEvent> node() { return node; }

    /** Cancelled by the dig-finish check, not refused: a short finish breaks later, a finish with no start never did. */
    public static boolean digTimed(@NotNull PlayerBlockBreakEvent event) {
        return TIMED.contains(event);
    }

    /** {@code world}'s chest rule: its profile chain, else the install config. */
    public ChestPlacement chestPlacement(@Nullable MechanicsWorld world) {
        return resolved(world).chestPlacement();
    }

    private BlocksConfigResolver.ResolvedBlocksConfig resolved(@Nullable MechanicsWorld world) {
        BlocksConfig scoped = polyp.profiles().resolveWorld(world, MechanicsKeys.BLOCKS);
        return BlocksConfigResolver.resolve(scoped != null ? scoped : config, new BlocksContext(world, services()));
    }

    // a finished dig, not an instant break or a game's own: short of the share it waits for the server's count
    private void onBreak(PlayerBlockBreakEvent event) {
        Player player = event.getPlayer();
        BlockVec at = event.getBlockPosition();
        BlockVec finished = finishing.remove(player.getUuid());
        if (finished == null || !finished.equals(at)) return;
        Dig dig = digs.get(player.getUuid());
        var cfg = resolved(MechanicsWorld.viewed(player));
        Double share = cfg.digFinishShare();
        if (share == null || share <= 0) return;
        if (dig == null || !dig.pos().equals(at)) { // vanilla breaks nothing for a finish it saw no start of
            event.setCancelled(true);
            TIMED.add(event);
            return;
        }
        int ticks = BlockBreakCalculation.breakTicks(event.getBlock(), player);
        if (ticks <= 0) return;
        long elapsed = TickSystem.tick(player) - dig.startTick();
        if ((elapsed + 1) / (double) ticks >= share) return;
        event.setCancelled(true);
        TIMED.add(event);
        // one pending at a time: a second short finish meanwhile is dropped
        if (cfg.digFinishLate()) late.putIfAbsent(player.getUuid(), new Late(MechanicsWorld.viewed(player), at, dig.startTick(), event.getBlockFace()));
    }

    // re-judged every tick with the current block, tool and footing; breaks whatever stands there once whole
    private void tickLate(Player player) {
        Late pending = late.get(player.getUuid());
        if (pending == null) return;
        MechanicsWorld world = MechanicsWorld.viewed(player);
        Block block = world == pending.world() ? world.getBlock(pending.pos()) : Block.AIR;
        if (block.air()) {
            late.remove(player.getUuid());
            return;
        }
        int ticks = BlockBreakCalculation.breakTicks(block, player);
        if (ticks == BlockBreakCalculation.UNBREAKABLE || TickSystem.tick(player) - pending.startTick() + 1 < ticks) return;
        late.remove(player.getUuid());
        world.breakBlock(player, pending.pos(), pending.face());
    }

    private ChestPlacement chestPlacementOf(Block.Getter view) {
        return chestPlacement(MechanicsWorld.ofView(view));
    }

    private void onPlace(PlayerBlockPlaceEvent event) {
        Block placing = event.getBlock();
        if (!LegacyChestPlacement.isChest(placing)) return;
        MechanicsWorld world = MechanicsWorld.viewed(event.getPlayer());
        if (chestPlacement(world) != ChestPlacement.LEGACY) return;
        if (!LegacyChestPlacement.canPlace(world, event.getBlockPosition(), placing)) event.setCancelled(true);
    }
}
