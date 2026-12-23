package io.github.term4.polyp.tracking;

import io.github.term4.polyp.api.event.client.ClientChangedEvent;
import io.github.term4.polyp.testsupport.FakePlayer;
import io.github.term4.polyp.testsupport.HeadlessServerTest;
import net.minestom.server.MinecraftServer;
import net.minestom.server.coordinate.Pos;
import net.minestom.server.event.EventListener;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ClientViewsTest extends HeadlessServerTest {

    @Test
    void redrawsOncePerChange() {
        FakePlayer fp = FakePlayer.connect(instance, new Pos(0.5, 65, 808.5), "ViewsOnce");
        var info = polyp.clientInfo();
        AtomicInteger drawn = new AtomicInteger();
        List<ClientChangedEvent> heard = new CopyOnWriteArrayList<>();
        EventListener<ClientChangedEvent> ear = EventListener.of(ClientChangedEvent.class, e -> {
            if (e.getPlayer() == fp.player) heard.add(e);
        });
        MinecraftServer.getGlobalEventHandler().addListener(ear);
        info.views().register("test:legacy", p -> p.compat().legacyClient(), p -> drawn.incrementAndGet());
        try {
            info.views().update(fp.player, () -> {});
            assertEquals(0, drawn.get(), "no change, no redraw");
            assertTrue(heard.isEmpty(), "and no event");

            info.setConnectionDetails(fp.player, "{\"version\": 47}");
            assertEquals(1, drawn.get());
            assertEquals(1, heard.size());
            assertEquals(47, heard.getFirst().after().protocol());

            info.setConnectionDetails(fp.player, "{\"version\": 47}");
            assertEquals(1, drawn.get(), "the same again moves nothing");
            assertEquals(1, heard.size());

            info.setProtocol(fp.player, 776);
            assertEquals(2, drawn.get(), "a mark back to modern");
            assertEquals(47, heard.getLast().before().protocol());
        } finally {
            info.views().unregister("test:legacy");
            MinecraftServer.getGlobalEventHandler().removeListener(ear);
            fp.player.remove();
        }
    }
}
