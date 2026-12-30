package io.github.term4.polyp.mechanics.blocks;

import io.github.term4.polyp.MechanicsKeys;
import io.github.term4.polyp.Polyp;
import io.github.term4.polyp.ScopedSystem;
import io.github.term4.polyp.mechanics.blocks.BlocksConfig.Placement;
import io.github.term4.polyp.mechanics.blocks.BlocksConfigResolver.BlocksContext;
import io.github.term4.polyp.mechanics.blocks.BlocksConfigResolver.ResolvedBlocksConfig;
import io.github.term4.polyp.platform.clientmods.Capability;
import io.github.term4.polyp.vri.BlockDrops;
import io.github.term4.polyp.world.MechanicsWorld;
import net.kyori.adventure.key.Key;
import net.minestom.server.MinecraftServer;
import net.minestom.server.event.EventFilter;
import net.minestom.server.event.EventListener;
import net.minestom.server.event.EventNode;
import net.minestom.server.coordinate.BlockVec;
import net.minestom.server.coordinate.Point;
import net.minestom.server.entity.Player;
import net.minestom.server.event.player.PlayerBlockBreakEvent;
import net.minestom.server.event.player.PlayerBlockPlaceEvent;
import net.minestom.server.event.player.PlayerDisconnectEvent;
import net.minestom.server.event.player.PlayerFinishDiggingEvent;
import net.minestom.server.event.player.PlayerPacketEvent;
import net.minestom.server.event.player.PlayerTickEvent;
import net.minestom.server.instance.block.BlockFace;
import net.minestom.server.network.packet.client.play.ClientPlayerActionPacket;
import io.github.term4.polyp.util.tick.TickSystem;
import net.minestom.server.event.trait.PlayerEvent;
import net.minestom.server.instance.block.Block;
import net.minestom.server.instance.block.BlockManager;
import net.minestom.server.instance.block.rule.BlockPlacementRule;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.WeakHashMap;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;
import java.util.function.Predicate;

/**
 * Block placement by era, resolved per WORLD. Install after the app's own placement rules: the ones registered by
 * then are what {@link Placement#MODERN} runs; {@link Placement#LEGACY} takes their slots.
 */
public final class BlocksSystem extends ScopedSystem<BlocksConfig> {

    private record Family(Predicate<Block> blocks, Function<ResolvedBlocksConfig, Placement> era,
                          LegacyPlacement legacy, Capability prediction) {}

    private static final Set<String> FACING = Set.of("piston", "sticky_piston", "dispenser", "dropper");
    private static final List<Family> FAMILIES = List.of(
            new Family(LegacyChestPlacement::isChest, ResolvedBlocksConfig::chestPlacement, new LegacyChestPlacement(), Capability.LEGACY_CHESTS),
            new Family(LegacyRailPlacement::isRail, ResolvedBlocksConfig::railPlacement, new LegacyRailPlacement(), Capability.LEGACY_RAILS),
            new Family(b -> FACING.contains(LegacySupport.name(b)), ResolvedBlocksConfig::facingPlacement, new LegacyFacingPlacement(), Capability.LEGACY_FACING),
            new Family(b -> LegacyAttachPlacement.has(LegacySupport.name(b)), ResolvedBlocksConfig::attachPlacement, new LegacyAttachPlacement(), Capability.LEGACY_ATTACH),
            new Family(b -> LegacyGroundPlacement.has(LegacySupport.name(b)), ResolvedBlocksConfig::groundPlacement, new LegacyGroundPlacement(), Capability.LEGACY_GROUND));
    private static final Map<Key, Family> BY_BLOCK = new HashMap<>();
    static {
        for (Block block : Block.values())
            for (Family family : FAMILIES) if (family.blocks().test(block)) BY_BLOCK.put(block.key(), family);
    }

    private record Dig(BlockVec pos, long startTick) {}

    private record Late(MechanicsWorld world, BlockVec pos, long startTick, BlockFace face) {}

    private final EventNode<@NotNull PlayerEvent> node;
    private Runnable changeHook = () -> {};
    private final PowerSources sources = new PowerSources(this::changed);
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
        system.sources.install();
        system.changeHook = MechanicsWorld.onBlockChange(system::changed);
        BlockManager manager = MinecraftServer.getBlockManager();
        BY_BLOCK.forEach((key, family) -> {
            Block block = Block.fromKey(key);
            BlockPlacementRule previous = manager.getBlockPlacementRule(block);
            if (previous instanceof EraPlacementRule ours) previous = ours.modern; // a re-install
            manager.registerBlockPlacementRule(new EraPlacementRule(block, previous, family.legacy(), system));
        });
        return system;
    }

    @Override
    public EventNode<@NotNull PlayerEvent> node() { return node; }

    @Override
    public void uninstall() {
        sources.uninstall();
        changeHook.run();
    }

    private void changed(MechanicsWorld world, Point pos, Block previous, Block now) {
        if (!LegacyPower.source(previous) && !LegacyPower.source(now)) return;
        if (placement(world, Block.RAIL) == Placement.LEGACY) LegacyRailPlacement.sourceChanged(world, pos.asBlockVec(), previous, now);
    }

    /** Cancelled by the dig-finish check, not refused: a short finish breaks later, a finish with no start never did. */
    public static boolean digTimed(@NotNull PlayerBlockBreakEvent event) {
        return TIMED.contains(event);
    }

    /** Whose rule places {@code block} in {@code world}. */
    public Placement placement(@Nullable MechanicsWorld world, Block block) {
        Family family = BY_BLOCK.get(block.key());
        return family != null ? family.era().apply(resolved(world)) : Placement.MODERN;
    }

    /** What a client mod is asked to predict in {@code world}. */
    public Set<Capability> predictions(@Nullable MechanicsWorld world) {
        ResolvedBlocksConfig cfg = resolved(world);
        Set<Capability> wanted = new HashSet<>();
        for (Family family : FAMILIES) if (family.era().apply(cfg) == Placement.LEGACY) wanted.add(family.prediction());
        return wanted;
    }

    void fall(@Nullable MechanicsWorld world, BlockVec at, Block block) {
        if (world != null) BlockDrops.fall(world, at, block, resolved(world).falls());
    }

    /** {@code world}'s blocks: its profile chain, else the install config. */
    public ResolvedBlocksConfig resolved(@Nullable MechanicsWorld world) {
        BlocksConfig scoped = polyp.profiles().resolveWorld(world, MechanicsKeys.BLOCKS);
        return BlocksConfigResolver.resolve(scoped != null ? scoped : config(), new BlocksContext(world, services()));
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
        int ticks = DigTime.ticks(event.getBlock(), player);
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
        int ticks = DigTime.ticks(block, player);
        if (ticks == DigTime.UNBREAKABLE || TickSystem.tick(player) - pending.startTick() + 1 < ticks) return;
        late.remove(player.getUuid());
        world.breakBlock(player, pending.pos(), pending.face());
    }

    private void onPlace(PlayerBlockPlaceEvent event) {
        Block placing = event.getBlock();
        MechanicsWorld world = MechanicsWorld.viewed(event.getPlayer());
        if (placement(world, placing) != Placement.LEGACY) return;
        if (!BY_BLOCK.get(placing.key()).legacy().allows(world, event.getBlockPosition(), event.getBlockFace(),
                event.getPlayer().getPosition().yaw(), placing)) event.setCancelled(true);
    }
}
