package io.github.term4.polyp.mechanics.frost;

import io.github.term4.polyp.MechanicsKeys;
import io.github.term4.polyp.mechanics.attribute.catalog.enchant.FrostWalker;
import io.github.term4.polyp.presets.vanilla.Attributes;
import io.github.term4.polyp.testsupport.FakePlayer;
import io.github.term4.polyp.testsupport.HeadlessServerTest;
import io.github.term4.polyp.world.MechanicsWorld;
import net.minestom.server.coordinate.Pos;
import net.minestom.server.coordinate.Vec;
import net.minestom.server.entity.EquipmentSlot;
import net.minestom.server.entity.Player;
import net.minestom.server.event.EventDispatcher;
import net.minestom.server.event.entity.EntityTickEvent;
import net.minestom.server.event.instance.InstanceTickEvent;
import net.minestom.server.instance.block.Block;
import net.minestom.server.item.Material;
import net.minestom.server.network.packet.client.play.ClientPlayerPositionPacket;
import net.minestom.server.network.packet.client.play.ClientTeleportConfirmPacket;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertTrue;

class FrostWalkerTest extends HeadlessServerTest {

    private static final int X = 100, Z = 100;

    private static void pool() {
        for (int x = X - 5; x <= X + 5; x++) for (int z = Z - 5; z <= Z + 5; z++) instance.setBlock(x, 63, z, Block.WATER);
        instance.setBlock(X, 63, Z, Block.STONE);
    }

    private static void drain() {
        for (int x = X - 5; x <= X + 5; x++) for (int z = Z - 5; z <= Z + 5; z++) instance.setBlock(x, 63, z, Block.STONE);
    }

    @Test
    void freezesDisk() {
        pool();
        Player p = FakePlayer.connect(instance, new Pos(X + 0.4, 64, Z + 0.5), "FrostWalker").player;
        try {
            polyp.profiles().setPlayer(p, MechanicsKeys.ATTRIBUTES, Attributes.config());
            p.addPacketToQueue(new ClientTeleportConfirmPacket(p.getLastSentTeleportId(), p.getPosition()));
            p.addPacketToQueue(new ClientPlayerPositionPacket(new Pos(X + 0.5, 64, Z + 0.5), (byte) 1));
            p.interpretPacketQueue();
            p.setEquipment(EquipmentSlot.BOOTS, enchanted(Material.DIAMOND_BOOTS, FrostWalker.KEY, 1));
            EventDispatcher.call(new EntityTickEvent(p));
            EventDispatcher.call(new EntityTickEvent(p));
            assertTrue(instance.getBlock(X - 2, 63, Z).compare(Block.FROSTED_ICE), "2 out: inside radius 3");
            assertTrue(instance.getBlock(X + 1, 63, Z + 1).compare(Block.FROSTED_ICE));
            assertTrue(instance.getBlock(X - 3, 63, Z).compare(Block.WATER), "3 out: past it");
            assertTrue(instance.getBlock(X + 2, 63, Z + 2).compare(Block.FROSTED_ICE), "2.83 diagonal: inside");
            assertTrue(instance.getBlock(X + 2, 63, Z + 3).compare(Block.WATER));
        } finally {
            p.remove();
            drain();
        }
    }

    @Test
    void meltsToWater() {
        MechanicsWorld world = MechanicsWorld.of(instance);
        var rules = new FrostedIce.Rules(1, 1, 1, 1, 1.0, 10, (w, pos) -> 15, Block.WATER);
        FrostedIce.place(world, new Vec(X + 20, 63, Z), rules);
        for (int i = 0; i < 10; i++) EventDispatcher.call(new InstanceTickEvent(instance, 0, 0));
        assertTrue(instance.getBlock(X + 20, 63, Z).compare(Block.WATER));
        instance.setBlock(X + 20, 63, Z, Block.STONE);
    }
}
