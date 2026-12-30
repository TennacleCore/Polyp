package io.github.term4.polyp.mechanics.blocks;

import io.github.term4.polyp.world.MechanicsWorld;
import net.minestom.server.MinecraftServer;
import net.minestom.server.coordinate.BlockVec;
import net.minestom.server.event.Event;
import net.minestom.server.event.EventNode;
import net.minestom.server.event.instance.InstanceBlockUpdateEvent;
import net.minestom.server.event.instance.InstanceChunkLoadEvent;
import net.minestom.server.event.instance.InstanceRegisterEvent;
import net.minestom.server.instance.Chunk;
import net.minestom.server.instance.Section;
import net.minestom.server.instance.block.Block;
import net.minestom.server.tag.Tag;

import java.util.HashMap;
import java.util.Map;

/** The power sources each chunk holds, a map's own included: an instance's update event names only the new block. */
final class PowerSources {

    // read and written under the chunk's lock
    private static final Tag<Map<BlockVec, Block>> HELD = Tag.Transient("polyp:power-sources");

    private final MechanicsWorld.BlockChangeHook hook;
    private final EventNode<Event> node = EventNode.all("polyp:power-sources");

    PowerSources(MechanicsWorld.BlockChangeHook hook) {
        this.hook = hook;
        node.addListener(InstanceChunkLoadEvent.class, e -> index(e.getChunk()));
        node.addListener(InstanceRegisterEvent.class, e -> e.getInstance().getChunks().forEach(PowerSources::index)); // a copy loads none
        node.addListener(InstanceBlockUpdateEvent.class, this::onUpdate);
    }

    void install() {
        MinecraftServer.getGlobalEventHandler().addChild(node);
        MinecraftServer.getInstanceManager().getInstances().forEach(instance -> instance.getChunks().forEach(PowerSources::index));
    }

    void uninstall() { MinecraftServer.getGlobalEventHandler().removeChild(node); }

    private static void index(Chunk chunk) {
        chunk.lockWriteLock();
        try {
            Map<BlockVec, Block> held = new HashMap<>();
            int y = chunk.getMinSection() * Chunk.CHUNK_SECTION_SIZE;
            for (Section section : chunk.getSections()) {
                BlockVec corner = new BlockVec(chunk.getChunkX() * Chunk.CHUNK_SIZE_X, y, chunk.getChunkZ() * Chunk.CHUNK_SIZE_Z);
                section.blockPalette().getAllPresent((dx, dy, dz, state) -> {
                    if (LegacyPower.source(state)) held.put(corner.add(dx, dy, dz), Block.fromStateId(state));
                });
                y += Chunk.CHUNK_SECTION_SIZE;
            }
            chunk.setTag(HELD, held);
        } finally {
            chunk.unlockWriteLock();
        }
    }

    private void onUpdate(InstanceBlockUpdateEvent event) {
        BlockVec at = event.getBlockPosition();
        Chunk chunk = event.getInstance().getChunkAt(at);
        if (chunk == null) return;
        Map<BlockVec, Block> held = chunk.getTag(HELD);
        if (held == null) {
            index(chunk);
            return;
        }
        Block now = event.getBlock();
        Block previous = LegacyPower.source(now) ? held.put(at, now) : held.remove(at);
        if (now.equals(previous)) return;
        hook.changed(MechanicsWorld.of(event.getInstance()), at, previous != null ? previous : Block.AIR, now);
    }
}
