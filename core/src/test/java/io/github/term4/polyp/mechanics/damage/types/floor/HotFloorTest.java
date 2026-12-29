package io.github.term4.polyp.mechanics.damage.types.floor;

import io.github.term4.polyp.MechanicsKeys;
import io.github.term4.polyp.MechanicsProfile;
import io.github.term4.polyp.mechanics.attribute.catalog.enchant.FrostWalker;
import io.github.term4.polyp.presets.vanilla.Attributes;
import io.github.term4.polyp.presets.vanilla.Damage;
import io.github.term4.polyp.testsupport.FakePlayer;
import io.github.term4.polyp.testsupport.HeadlessServerTest;
import net.minestom.server.coordinate.Pos;
import net.minestom.server.entity.EquipmentSlot;
import net.minestom.server.entity.Player;
import net.minestom.server.event.EventDispatcher;
import net.minestom.server.event.instance.InstanceTickEvent;
import net.minestom.server.instance.block.Block;
import net.minestom.server.item.Material;
import net.minestom.server.network.packet.client.play.ClientPlayerPositionPacket;
import net.minestom.server.network.packet.client.play.ClientTeleportConfirmPacket;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.function.Consumer;

import static org.junit.jupiter.api.Assertions.assertEquals;

class HotFloorTest extends HeadlessServerTest {

    private static final int X = 130, Z = 130;

    // the vanilla18 install never starts it
    @BeforeAll
    static void start() {
        services.damage().registry().enable(HotFloorDamage.KEY);
    }

    @AfterAll
    static void stop() {
        services.damage().registry().disable(HotFloorDamage.KEY);
    }

    private static float standOnMagma(String name, boolean modern, Consumer<Player> setup) {
        instance.setBlock(X, 63, Z, Block.MAGMA_BLOCK);
        Player p = FakePlayer.connect(instance, new Pos(X + 0.4, 64, Z + 0.5), name).player;
        try {
            if (modern) {
                polyp.profiles().setPlayer(p, MechanicsProfile.builder()
                        .set(MechanicsKeys.DAMAGE, Damage.config())
                        .set(MechanicsKeys.ATTRIBUTES, Attributes.config())
                        .build());
            }
            p.addPacketToQueue(new ClientTeleportConfirmPacket(p.getLastSentTeleportId(), p.getPosition()));
            p.addPacketToQueue(new ClientPlayerPositionPacket(new Pos(X + 0.5, 64, Z + 0.5), (byte) 1));
            p.interpretPacketQueue();
            setup.accept(p);
            EventDispatcher.call(new InstanceTickEvent(instance, 0, 0));
            return p.getHealth();
        } finally {
            p.remove();
            instance.setBlock(X, 63, Z, Block.STONE);
        }
    }

    @Test
    void burnsModern() {
        assertEquals(19f, standOnMagma("MagmaModern", true, p -> {}), 1e-4);
    }

    @Test
    void sneakingIsSafe() {
        assertEquals(20f, standOnMagma("MagmaSneak", true, p -> p.setSneaking(true)), 1e-4);
    }

    @Test
    void frostWalkerImmune() {
        assertEquals(20f, standOnMagma("MagmaFrost", true,
                p -> p.setEquipment(EquipmentSlot.BOOTS, enchanted(Material.DIAMOND_BOOTS, FrostWalker.KEY, 1))), 1e-4);
    }

    @Test
    void legacyHasNone() {
        assertEquals(20f, standOnMagma("MagmaLegacy", false, p -> {}), 1e-4);
    }
}
