package io.github.term4.polyp.platform.player;

import io.github.term4.polyp.testsupport.FakePlayer;
import io.github.term4.polyp.testsupport.HeadlessServerTest;
import net.minestom.server.coordinate.Pos;
import net.minestom.server.entity.PlayerSkin;
import net.minestom.server.network.packet.server.play.DestroyEntitiesPacket;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertTrue;

class SelfDestroyTest extends HeadlessServerTest {

    @Test
    void skinChangeKeepsYou() {
        FakePlayer own = FakePlayer.connect(instance, new Pos(0.5, 65, 0.5), "SkinOwner");
        FakePlayer other = FakePlayer.connect(instance, new Pos(2.5, 65, 0.5), "SkinWatcher");
        try {
            assertTrue(own.player.isViewer(other.player));
            own.sent.clear();
            other.sent.clear();
            own.player.setSkin(new PlayerSkin("textures", "signature"));
            int id = own.player.getEntityId();
            assertTrue(own.sent(DestroyEntitiesPacket.class).stream().noneMatch(p -> p.entityIds().contains(id)));
            assertTrue(other.sent(DestroyEntitiesPacket.class).stream().anyMatch(p -> p.entityIds().contains(id)), "others redraw them");
        } finally {
            own.player.remove();
            other.player.remove();
        }
    }
}
