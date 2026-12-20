package io.github.term4.polyp.platform.compatibility;

import io.github.term4.polyp.MechanicsKeys;
import io.github.term4.polyp.MechanicsProfile;
import io.github.term4.polyp.platform.clientmods.Capability;
import io.github.term4.polyp.platform.player.PolypPlayer;
import io.github.term4.polyp.testsupport.FakePlayer;
import io.github.term4.polyp.testsupport.HeadlessServerTest;
import io.github.term4.polyp.testsupport.TestMods;
import io.github.term4.polyp.tracking.ClientFact;
import io.github.term4.polyp.util.LegacyShapes;
import net.minestom.server.collision.BoundingBox;
import net.minestom.server.coordinate.Pos;
import net.minestom.server.coordinate.Vec;
import net.minestom.server.instance.block.Block;
import net.minestom.server.network.packet.client.play.ClientPlayerPositionPacket;
import net.minestom.server.network.packet.client.play.ClientTeleportConfirmPacket;
import net.minestom.server.network.packet.server.play.PlayerPositionAndLookPacket;
import org.junit.jupiter.api.Test;

import java.util.function.Consumer;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Places a 1.8 client stands that the server's own shapes call solid. */
class CompatShapesTest extends HeadlessServerTest {

    private static final BoundingBox PLAYER = new BoundingBox(0.6, 1.8, 0.6);
    private static final Block HOPPER = Block.HOPPER;
    private static final Block PANE = Block.GLASS_PANE.withProperty("north", "true");

    private static final Consumer<PolypPlayer> LEGACY = p -> polyp.clientInfo().setProtocol(p, 47);
    private static final Consumer<PolypPlayer> MOD = p -> TestMods.defer(p.compat(), Capability.LEGACY_BLOCKS, Capability.CRAWL_POSE_OFF);
    private static final Consumer<PolypPlayer> MODERN = p -> {};

    private static int pullBacks(String name, Block block, Pos from, Pos to, Consumer<PolypPlayer> client) {
        var before = polyp.profiles().global();
        FakePlayer p = null;
        instance.setBlock(0, 92, 0, block);
        try {
            polyp.profiles().setGlobal((before != null ? before.toBuilder() : MechanicsProfile.builder())
                    .set(MechanicsKeys.COMPAT, Compat18.config()).build());
            p = FakePlayer.connect(instance, new Pos(0.5, 65, 0.5), name);
            client.accept((PolypPlayer) p.player);
            p.player.teleport(from).join();
            p.player.addPacketToQueue(new ClientTeleportConfirmPacket(p.player.getLastSentTeleportId(), p.player.getPosition()));
            p.player.interpretPacketQueue();
            p.sent.clear();
            p.player.addPacketToQueue(new ClientPlayerPositionPacket(to, false, false));
            p.player.interpretPacketQueue();
            return p.sent(PlayerPositionAndLookPacket.class).size();
        } finally {
            if (p != null) p.player.remove();
            polyp.profiles().setGlobal(before);
            instance.setBlock(0, 92, 0, Block.AIR);
        }
    }

    private static void standsIn(String name, Block block, Pos from, Pos to) {
        assertEquals(0, pullBacks(name + "L", block, from, to, LEGACY), "1.8.9");
        assertEquals(0, pullBacks(name + "C", block, from, to, MOD), "a mod with 1.8 shapes");
        assertEquals(1, pullBacks(name + "M", block, from, to, MODERN), "a modern client has no business there");
    }

    @Test
    void theFloorOfAHopper() {
        standsIn("ShHop", HOPPER, new Pos(0.5, 92.8, 0.5), new Pos(0.5, 92.625, 0.5));
    }

    @Test
    void theEndOfAPane() {
        standsIn("ShPane", PANE, new Pos(0.5, 92, 1), new Pos(0.5, 92, 0.8));
    }

    @Test
    void aWallIsAWall() {
        Pos from = new Pos(0.5, 92, 1.5), to = new Pos(0.5, 92, 1.2);
        assertEquals(1, pullBacks("ShWalL", Block.STONE, from, to, LEGACY));
        assertEquals(1, pullBacks("ShWalC", Block.STONE, from, to, MOD), "whatever poses its mod has off");
    }

    @Test
    void tableCoversEveryState() {
        Vec inside = new Vec(0.5, 0.625, 0.5);
        assertFalse(LegacyShapes.collides(HOPPER, inside, PLAYER));
        assertTrue(LegacyShapes.collides(HOPPER, inside.sub(0, 0.1, 0), PLAYER));
        assertFalse(LegacyShapes.collides(Block.STONE, new Vec(0.5, 1, 0.5), PLAYER));
        // a bed has no gap under it
        for (Block bed : Block.BLUE_BED.possibleStates())
            assertTrue(LegacyShapes.collides(bed, new Vec(0.5, -1.7, 0.5), PLAYER));
    }

    @Test
    void theEyeOfAnUprightMod() {
        FakePlayer p = FakePlayer.connect(instance, new Pos(0.5, 65, 896.5), "ShEye");
        try {
            CompatState compat = ((PolypPlayer) p.player).compat();
            assertArrayEquals(new double[]{1.62, 1.27, 0.4}, ClientEye.candidates(p.player, polyp.clientInfo()));
            TestMods.defer(compat, Capability.CRAWL_POSE_OFF, Capability.SWIM_POSE_OFF, Capability.GLIDE_POSE_OFF, Capability.LEGACY_SNEAK_HEIGHT);
            assertArrayEquals(new double[]{1.62, 1.54}, ClientEye.candidates(p.player, polyp.clientInfo()));
            assertTrue(compat.does(ClientFact.NO_CRAWL_POSE));
        } finally {
            p.player.remove();
        }
    }
}
