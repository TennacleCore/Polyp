package io.github.term4.polyp.platform.compatibility;

import io.github.term4.polyp.platform.compatibility.CompatConfig.SprintGate;
import io.github.term4.polyp.platform.player.PolypPlayer;
import io.github.term4.polyp.testsupport.FakePlayer;
import io.github.term4.polyp.testsupport.HeadlessServerTest;
import io.github.term4.polyp.tracking.ClientVersion;
import io.github.term4.polyp.world.MechanicsWorld;
import net.minestom.server.coordinate.Pos;
import net.minestom.server.coordinate.Vec;
import net.minestom.server.entity.EntityPose;
import net.minestom.server.entity.GameMode;
import net.minestom.server.instance.block.Block;
import net.minestom.server.instance.fluid.Fluid;
import net.minestom.server.network.packet.server.common.TagsPacket;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SwimZonesTest extends HeadlessServerTest {

    private static final CompatConfig NO_SWIM = CompatConfig.builder().suppressSwim(SprintGate.FOOD).build();
    private static final CompatConfig SWIM = CompatConfig.builder().build();

    // deep water at x 640..641, z = the row
    private static void pool(int z) {
        for (int x = 640; x <= 641; x++) {
            instance.setBlock(x, 64, z, Block.WATER);
            instance.setBlock(x, 65, z, Block.WATER);
        }
    }

    private static FakePlayer join(int z, String name, int protocol, CompatConfig cfg) {
        instance.loadChunk(40, z >> 4).join();
        pool(z);
        FakePlayer fp = FakePlayer.connect(instance, new Pos(640.5, 64, z + 0.5), name);
        polyp.clientInfo().setConnectionDetails(fp.player, "{\"version\": " + protocol + "}");
        ((PolypPlayer) fp.player).compat().apply(cfg, fp.player);
        return fp;
    }

    private static int[] swimmable(TagsPacket packet) {
        for (TagsPacket.Registry registry : packet.registries()) {
            if (!registry.registry().equals(SwimTag.FLUID_REGISTRY)) continue;
            for (TagsPacket.Tag tag : registry.tags()) if (tag.identifier().equals(SwimTag.SWIMMABLE)) return tag.entries();
        }
        throw new AssertionError("no swimmable tag");
    }

    @Test
    void theSmallestZoneDecides() {
        MechanicsWorld world = MechanicsWorld.of(instance);
        Runnable ocean = SwimZones.add(world, new Vec(600, 0, 1000), new Vec(700, 100, 1100), true);
        Runnable fountain = SwimZones.add(world, new Vec(650, 60, 1050), new Vec(652, 70, 1052), false);
        try {
            assertEquals(Boolean.TRUE, SwimZones.at(world, new Vec(620, 64, 1020)));
            assertEquals(Boolean.FALSE, SwimZones.at(world, new Vec(651, 64, 1051)));
            assertNull(SwimZones.at(world, new Vec(500, 64, 1020)));
            fountain.run();
            assertEquals(Boolean.TRUE, SwimZones.at(world, new Vec(651, 64, 1051)));
        } finally {
            ocean.run();
            fountain.run();
        }
    }

    @Test
    void aNewClientTakesTheTag() {
        FakePlayer fp = join(976, "SwimTag", ClientVersion.SWIMMABLE_TAG_PROTOCOL, NO_SWIM);
        PolypPlayer op = (PolypPlayer) fp.player;
        MechanicsWorld world = MechanicsWorld.of(instance);
        Runnable zone = null;
        try {
            fp.sent.clear();
            CompatSprint.tick(op);
            List<TagsPacket> tags = fp.sent(TagsPacket.class);
            assertEquals(1, tags.size());
            assertArrayEquals(new int[0], swimmable(tags.getFirst()));
            assertTrue(tags.getFirst().registries().stream().anyMatch(r -> r.registry().equals("minecraft:block")),
                    "the whole packet: Via would refill a missing registry with its new tags alone");
            assertNull(op.compat().sprintGate(), "no hunger trick on a client that reads the tag");

            op.setPose(EntityPose.SWIMMING);
            assertEquals(EntityPose.STANDING, op.getPose(), "the pose is still held through the round trip");

            fp.sent.clear();
            CompatSprint.tick(op);
            assertTrue(fp.sent(TagsPacket.class).isEmpty(), "sent once, on a change");

            op.setGameMode(GameMode.CREATIVE);
            CompatSprint.tick(op);
            assertTrue(fp.sent(TagsPacket.class).isEmpty(), "creative keeps the tag: mayfly slips only the gates");
            op.setGameMode(GameMode.SURVIVAL);

            zone = SwimZones.add(world, new Vec(630, 50, 970), new Vec(650, 80, 980), true);
            CompatSprint.tick(op);
            assertArrayEquals(new int[]{Fluid.FLOWING_WATER.id(), Fluid.WATER.id()},
                    swimmable(fp.sent(TagsPacket.class).getLast()));
            op.setPose(EntityPose.SWIMMING);
            assertEquals(EntityPose.SWIMMING, op.getPose(), "a swimmable zone lets the pose stand");
        } finally {
            if (zone != null) zone.run();
            fp.player.remove();
        }
    }

    @Test
    void anOlderClientKeepsTheGate() {
        FakePlayer fp = join(992, "SwimGate", 774, SWIM);
        PolypPlayer op = (PolypPlayer) fp.player;
        Runnable fountain = SwimZones.add(MechanicsWorld.of(instance), new Vec(638, 60, 990), new Vec(643, 70, 994), false);
        try {
            fp.sent.clear();
            CompatSprint.tick(op);
            assertEquals(SprintGate.FOOD, op.compat().sprintGate(), "a forbidding zone where the profile swims");
            assertTrue(fp.sent(TagsPacket.class).isEmpty());

            fountain.run();
            CompatSprint.tick(op);
            assertNull(op.compat().sprintGate());
        } finally {
            fountain.run();
            fp.player.remove();
        }
    }

    @Test
    void theTagCanBeTurnedOff() {
        FakePlayer fp = join(1008, "SwimNoTag", ClientVersion.SWIMMABLE_TAG_PROTOCOL,
                NO_SWIM.toBuilder().swimTag(false).build());
        PolypPlayer op = (PolypPlayer) fp.player;
        try {
            fp.sent.clear();
            CompatSprint.tick(op);
            assertTrue(fp.sent(TagsPacket.class).isEmpty());
            assertEquals(SprintGate.FOOD, op.compat().sprintGate());
            assertFalse(op.compat().usesSwimTag());
        } finally {
            fp.player.remove();
        }
    }
}
