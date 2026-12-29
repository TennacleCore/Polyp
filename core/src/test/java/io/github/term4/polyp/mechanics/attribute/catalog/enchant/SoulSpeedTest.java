package io.github.term4.polyp.mechanics.attribute.catalog.enchant;

import io.github.term4.polyp.MechanicsKeys;
import io.github.term4.polyp.presets.vanilla.Attributes;
import io.github.term4.polyp.testsupport.FakePlayer;
import io.github.term4.polyp.testsupport.HeadlessServerTest;
import net.minestom.server.coordinate.Pos;
import net.minestom.server.entity.EquipmentSlot;
import net.minestom.server.entity.Player;
import net.minestom.server.entity.attribute.Attribute;
import net.minestom.server.event.EventDispatcher;
import net.minestom.server.event.entity.EntityTickEvent;
import net.minestom.server.instance.block.Block;
import net.minestom.server.item.Material;
import net.minestom.server.network.packet.client.play.ClientPlayerPositionPacket;
import net.minestom.server.network.packet.client.play.ClientTeleportConfirmPacket;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class SoulSpeedTest extends HeadlessServerTest {

    private static void step(Player p, Pos to) {
        p.addPacketToQueue(new ClientPlayerPositionPacket(to, (byte) 1));
        p.interpretPacketQueue();
        EventDispatcher.call(new EntityTickEvent(p));
    }

    @Test
    void boostsOnSoulSand() {
        instance.setBlock(80, 63, 80, Block.SOUL_SAND);
        Player p = FakePlayer.connect(instance, new Pos(80.5, 64, 80.5), "SoulWalker").player;
        try {
            polyp.profiles().setPlayer(p, MechanicsKeys.ATTRIBUTES, Attributes.config());
            p.addPacketToQueue(new ClientTeleportConfirmPacket(p.getLastSentTeleportId(), p.getPosition()));
            double base = p.getAttributeValue(Attribute.MOVEMENT_SPEED);
            p.setEquipment(EquipmentSlot.BOOTS, enchanted(Material.DIAMOND_BOOTS, SoulSpeed.KEY, 3));
            step(p, new Pos(80.5, 64, 80.5));
            step(p, new Pos(80.5, 64, 80.5));
            assertEquals(base + 0.0615, p.getAttributeValue(Attribute.MOVEMENT_SPEED), 1e-9);
            assertEquals(1.0, p.getAttributeValue(Attribute.MOVEMENT_EFFICIENCY), 1e-9);
            step(p, new Pos(82.5, 64, 80.5));
            assertEquals(base, p.getAttributeValue(Attribute.MOVEMENT_SPEED), 1e-9);
            assertEquals(0.0, p.getAttributeValue(Attribute.MOVEMENT_EFFICIENCY), 1e-9);
        } finally {
            p.remove();
            instance.setBlock(80, 63, 80, Block.STONE);
        }
    }
}
