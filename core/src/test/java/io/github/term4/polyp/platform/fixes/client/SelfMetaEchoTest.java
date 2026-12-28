package io.github.term4.polyp.platform.fixes.client;

import io.github.term4.polyp.platform.player.PolypPlayer;
import io.github.term4.polyp.testsupport.FakePlayer;
import io.github.term4.polyp.testsupport.HeadlessServerTest;
import net.minestom.server.coordinate.Pos;
import net.minestom.server.network.packet.server.play.EntityMetaDataPacket;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The shared flag byte under client input: predicted bits stay home, a server-owned bit's change goes out whole. */
class SelfMetaEchoTest extends HeadlessServerTest {

    private static final byte SPRINTING = 0x08, GLOWING = 0x40;

    private static List<Byte> selfFlags(FakePlayer p) {
        return p.sent(EntityMetaDataPacket.class).stream()
                .filter(m -> m.entityId() == p.player.getEntityId() && m.entries().containsKey(0))
                .map(m -> (Byte) m.entries().get(0).value()).toList();
    }

    @Test
    void sprintEchoStaysHome() {
        FakePlayer p = FakePlayer.connect(instance, new Pos(44.5, 64, 40.5), "MetaSprint");
        try {
            PolypPlayer op = (PolypPlayer) p.player;
            p.sent.clear();
            op.suppressSelf(() -> op.setSprinting(true));
            assertTrue(selfFlags(p).isEmpty());
        } finally {
            p.player.remove();
        }
    }

    @Test
    void glowOffReachesSelf() {
        FakePlayer p = FakePlayer.connect(instance, new Pos(46.5, 64, 40.5), "MetaGlowOff");
        try {
            PolypPlayer op = (PolypPlayer) p.player;
            op.setGlowing(true);
            p.sent.clear();
            op.suppressSelf(() -> op.setGlowing(false));
            assertEquals(List.of((byte) 0), selfFlags(p));
        } finally {
            p.player.remove();
        }
    }

    @Test
    void glowKeepsSprint() {
        FakePlayer p = FakePlayer.connect(instance, new Pos(48.5, 64, 40.5), "MetaGlowRun");
        try {
            PolypPlayer op = (PolypPlayer) p.player;
            op.suppressSelf(() -> op.setSprinting(true));
            p.sent.clear();
            op.suppressSelf(() -> op.setGlowing(true));
            assertEquals(List.of((byte) (SPRINTING | GLOWING)), selfFlags(p));
        } finally {
            p.player.remove();
        }
    }
}
