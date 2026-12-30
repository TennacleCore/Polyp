package io.github.term4.polyp.platform.player;

import io.github.term4.polyp.testsupport.FakePlayer;
import io.github.term4.polyp.testsupport.HeadlessServerTest;
import net.minestom.server.MinecraftServer;
import net.minestom.server.coordinate.Pos;
import net.minestom.server.exception.ExceptionHandler;
import net.minestom.server.network.packet.client.ClientPacket;
import net.minestom.server.network.packet.client.play.ClientHeldItemChangePacket;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class InboundPacketsTest extends HeadlessServerTest {

    private final List<Runnable> handles = new ArrayList<>();
    private FakePlayer p;

    @BeforeEach
    void connect() {
        p = FakePlayer.connect(flatInstance(null), new Pos(8.5, 64, 8.5), "In" + System.nanoTime() % 1_000_000);
    }

    @AfterEach
    void clear() {
        handles.forEach(Runnable::run);
        p.player.remove();
    }

    private int slotAfter(int slot) {
        p.player.addPacketToQueue(new ClientHeldItemChangePacket((short) slot));
        p.player.interpretPacketQueue();
        return p.player.getHeldSlot();
    }

    @Test
    void dropsUntilRemoved() {
        handles.add(InboundPackets.filter((player, packet) ->
                player != p.player || !(packet instanceof ClientHeldItemChangePacket)));
        assertEquals(0, slotAfter(3));
        handles.removeFirst().run();
        assertEquals(3, slotAfter(3));
    }

    @Test
    void seesOnArrival() {
        List<ClientPacket> seen = new ArrayList<>();
        handles.add(InboundPackets.filter((player, packet) -> seen.add(packet)));
        var packet = new ClientHeldItemChangePacket((short) 4);
        p.player.addPacketToQueue(packet);
        assertEquals(List.of(packet), seen);
        assertEquals(0, p.player.getHeldSlot());
    }

    @Test
    void throwingFilterAdmits() {
        ExceptionHandler before = MinecraftServer.getExceptionManager().getExceptionHandler();
        List<Throwable> caught = new ArrayList<>();
        MinecraftServer.getExceptionManager().setExceptionHandler(caught::add);
        try {
            handles.add(InboundPackets.filter((player, packet) -> { throw new IllegalStateException("test"); }));
            assertEquals(5, slotAfter(5));
            assertEquals(1, caught.size());
        } finally {
            MinecraftServer.getExceptionManager().setExceptionHandler(before);
        }
    }
}
