package io.github.term4.polyp.platform.player;

import io.github.term4.polyp.MechanicsKeys;
import io.github.term4.polyp.testsupport.FakePlayer;
import io.github.term4.polyp.testsupport.HeadlessServerTest;
import net.minestom.server.coordinate.Pos;
import net.minestom.server.entity.MetadataDef;
import net.minestom.server.instance.Instance;
import net.minestom.server.network.packet.server.play.EntityMetaDataPacket;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Objects;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class HealthMaskTest extends HeadlessServerTest {

    private static List<Float> health(FakePlayer viewer, FakePlayer of) {
        return viewer.sent(EntityMetaDataPacket.class).stream().filter(p -> p.entityId() == of.player.getEntityId())
                .map(p -> p.entries().get(MetadataDef.LivingEntity.HEALTH.index())).filter(Objects::nonNull)
                .map(e -> (Float) e.value()).toList();
    }

    @Test
    void othersSeeOnlyAlive() {
        Instance inst = flatInstance(null);
        FakePlayer hurt = FakePlayer.connect(inst, new Pos(8.5, 64, 8.5), "MaskHurt");
        polyp.profiles().setPlayer(hurt.player, MechanicsKeys.PLAYER, PlayerConfig.builder().maskHealth(true).build());
        hurt.player.setHealth(7f);
        FakePlayer viewer = FakePlayer.connect(inst, new Pos(9.5, 64, 8.5), "MaskViewer");
        hurt.player.updateNewViewer(viewer.player);
        assertEquals(1f, health(viewer, hurt).getLast(), "the spawn's metadata");
        hurt.player.addViewer(viewer.player);
        viewer.sent.clear();
        hurt.sent.clear();
        hurt.player.setHealth(5f);
        assertEquals(List.of(1f), health(viewer, hurt).stream().distinct().toList());
        assertEquals(5f, health(hurt, hurt).getLast(), "its own client");
        polyp.profiles().setPlayer(hurt.player, null);
        assertEquals(5f, health(viewer, hurt).getLast(), "off, the truth goes out");
        assertTrue(health(viewer, hurt).stream().noneMatch(h -> h == 7f));
    }
}
