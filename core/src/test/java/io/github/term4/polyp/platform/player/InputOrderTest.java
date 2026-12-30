package io.github.term4.polyp.platform.player;

import io.github.term4.polyp.MechanicsKeys;
import io.github.term4.polyp.MechanicsProfile;
import io.github.term4.polyp.testsupport.FakePlayer;
import io.github.term4.polyp.testsupport.HeadlessServerTest;
import net.minestom.server.MinecraftServer;
import net.minestom.server.coordinate.Pos;
import net.minestom.server.event.EventFilter;
import net.minestom.server.event.EventNode;
import net.minestom.server.event.trait.PlayerEvent;
import net.minestom.server.event.player.PlayerPacketEvent;
import net.minestom.server.instance.Instance;
import net.minestom.server.network.packet.client.ClientPacket;
import net.minestom.server.network.packet.client.play.ClientAttackPacket;
import net.minestom.server.network.packet.client.play.ClientHeldItemChangePacket;
import net.minestom.server.network.packet.client.play.ClientPlayerPositionPacket;
import net.minestom.server.network.packet.client.play.ClientTeleportConfirmPacket;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class InputOrderTest extends HeadlessServerTest {

    private static FakePlayer join(InputOrder order, String name) {
        Instance inst = flatInstance(MechanicsProfile.builder()
                .set(MechanicsKeys.PLAYER, PlayerConfig.builder().inputOrder(order).build()).build());
        FakePlayer p = FakePlayer.connect(inst, new Pos(8.5, 64, 8.5), name);
        // Minestom drops moves until the spawn teleport is confirmed
        p.player.addPacketToQueue(new ClientTeleportConfirmPacket(p.player.getLastSentTeleportId(), p.player.getPosition()));
        return p;
    }

    // Minestom's server tick: global scheduler, then each instance (its scheduler first), then the entities
    private static void serverTick(FakePlayer p) {
        MinecraftServer.getSchedulerManager().processTick();
        long now = System.currentTimeMillis();
        p.player.getInstance().tick(now);
        p.player.update(now);
        MinecraftServer.getSchedulerManager().processTickEnd();
    }

    private static double yInNextTickTask(InputOrder order, String name) {
        FakePlayer p = join(order, name);
        try {
            serverTick(p); // the repeating drain's first run
            AtomicReference<Double> seen = new AtomicReference<>();
            p.player.getInstance().scheduleNextTick(in -> seen.set(p.player.getPosition().y()));
            p.player.addPacketToQueue(new ClientPlayerPositionPacket(new Pos(8.5, 65, 8.5), (byte) 0));
            serverTick(p);
            return seen.get();
        } finally {
            p.player.remove();
        }
    }

    @Test
    void vanillaMovesBeforeTasks() {
        assertEquals(65, yInNextTickTask(InputOrder.VANILLA, "IoVan"), 1e-9);
    }

    @Test
    void minestomMovesInUpdate() {
        assertEquals(64, yInNextTickTask(InputOrder.MINESTOM, "IoMin"), 1e-9);
    }

    @Test
    void rankedKindGoesLast() {
        FakePlayer p = join(InputOrder.VANILLA.last(ClientPlayerPositionPacket.class), "IoRank");
        List<Class<?>> handled = new CopyOnWriteArrayList<>();
        EventNode<PlayerEvent> node = EventNode.type("io-test", EventFilter.PLAYER);
        node.addListener(PlayerPacketEvent.class, e -> { if (e.getPlayer() == p.player) handled.add(e.getPacket().getClass()); });
        MinecraftServer.getGlobalEventHandler().addChild(node);
        try {
            serverTick(p);
            handled.clear();
            ClientPacket move = new ClientPlayerPositionPacket(new Pos(8.5, 65, 8.5), (byte) 0);
            p.player.addPacketToQueue(move);
            p.player.addPacketToQueue(new ClientHeldItemChangePacket((short) 3));
            serverTick(p);
            assertEquals(List.of(ClientHeldItemChangePacket.class, ClientPlayerPositionPacket.class), handled);
        } finally {
            MinecraftServer.getGlobalEventHandler().removeChild(node);
            p.player.remove();
        }
    }

    @Test
    void attackDrainsOnArrival() throws InterruptedException {
        FakePlayer p = join(InputOrder.VANILLA.onArrival(ClientAttackPacket.class), "IoArr");
        List<Class<?>> handled = new CopyOnWriteArrayList<>();
        CountDownLatch attacked = new CountDownLatch(1);
        EventNode<PlayerEvent> node = EventNode.type("io-arrival", EventFilter.PLAYER);
        node.addListener(PlayerPacketEvent.class, e -> {
            if (e.getPlayer() != p.player) return;
            handled.add(e.getPacket().getClass());
            if (e.getPacket() instanceof ClientAttackPacket) attacked.countDown();
        });
        MinecraftServer.getGlobalEventHandler().addChild(node);
        try {
            serverTick(p);
            // the harness never runs the dispatcher, so the player has no tick thread to lock until one pass
            MinecraftServer.process().dispatcher().updateAndAwait(System.currentTimeMillis());
            handled.clear();
            p.player.addPacketToQueue(new ClientHeldItemChangePacket((short) 3));
            assertEquals(List.of(), handled);
            p.player.addPacketToQueue(new ClientAttackPacket(Integer.MAX_VALUE));
            assertTrue(attacked.await(5, TimeUnit.SECONDS));
            assertEquals(List.of(ClientHeldItemChangePacket.class, ClientAttackPacket.class), handled);
            serverTick(p);
            assertEquals(2, handled.size());
        } finally {
            MinecraftServer.getGlobalEventHandler().removeChild(node);
            p.player.remove();
        }
    }

    @Test
    void lateMoveWaitsForNextTick() {
        FakePlayer p = join(InputOrder.VANILLA, "IoLate");
        try {
            serverTick(p);
            MinecraftServer.getSchedulerManager().processTick();
            p.player.addPacketToQueue(new ClientPlayerPositionPacket(new Pos(8.5, 65, 8.5), (byte) 0));
            p.player.update(System.currentTimeMillis()); // the same tick's entity pass
            assertEquals(64, p.player.getPosition().y(), 1e-9);
            MinecraftServer.getSchedulerManager().processTickEnd();
            serverTick(p);
            assertEquals(65, p.player.getPosition().y(), 1e-9);
        } finally {
            p.player.remove();
        }
    }
}
