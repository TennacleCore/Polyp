package io.github.term4.polyp.platform.compatibility;

import io.github.term4.polyp.MechanicsKeys;
import io.github.term4.polyp.MechanicsProfile;
import io.github.term4.polyp.presets.Preset;
import io.github.term4.polyp.testsupport.FakePlayer;
import io.github.term4.polyp.testsupport.HeadlessServerTest;
import net.minestom.server.coordinate.Pos;
import net.minestom.server.coordinate.Vec;
import net.minestom.server.instance.block.Block;
import net.minestom.server.network.packet.client.ClientPacket;
import net.minestom.server.network.packet.client.play.ClientPlayerPositionAndRotationPacket;
import net.minestom.server.network.packet.client.play.ClientPlayerPositionPacket;
import net.minestom.server.network.packet.client.play.ClientTeleportConfirmPacket;
import net.minestom.server.network.packet.server.play.EntityVelocityPacket;
import net.minestom.server.network.packet.server.play.PlayerPositionAndLookPacket;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Pull-backs out of a just-placed block, replayed from the Hypixel (2026-12-16) and MineMen (2026-12-15) captures. */
class CompatSetbackTest extends HeadlessServerTest {

    private static final int FLOOR = 91;
    private static final double TOP = FLOOR + 2;

    private record Move(double x, double y, boolean ground) {
        Pos pos() { return new Pos(x, y, 0.5); }
    }

    private static Move air(double x, double y) { return new Move(x, y, false); }
    private static Move ground(double x) { return new Move(x, FLOOR + 1, true); }

    private static void send(FakePlayer p, ClientPacket packet) {
        p.player.addPacketToQueue(packet);
        p.player.interpretPacketQueue();
    }

    private static void move(FakePlayer p, Move m) {
        send(p, new ClientPlayerPositionPacket(m.pos(), m.ground(), false));
    }

    private interface Check {
        void run(FakePlayer p);
    }

    /** Walks {@code path}, the block landing before the last {@code blind} moves. */
    private static void replay(String name, Preset preset, int blockX, int blind, List<Move> path, Check check) {
        var before = polyp.profiles().global();
        FakePlayer p = null;
        for (int x = -6; x <= 6; x++) instance.setBlock(x, FLOOR, 0, Block.STONE);
        try {
            polyp.profiles().setGlobal((before != null ? before.toBuilder() : MechanicsProfile.builder())
                    .set(MechanicsKeys.COMPAT, preset.compat()).build());
            p = FakePlayer.connect(instance, new Pos(0.5, 65, 0.5), name);
            polyp.clientInfo().setProtocol(p.player, 47);
            p.player.teleport(path.getFirst().pos()).join();
            send(p, new ClientTeleportConfirmPacket(p.player.getLastSentTeleportId()));
            for (Move m : path.subList(1, path.size() - blind)) move(p, m);
            p.sent.clear();
            instance.setBlock(blockX, FLOOR + 1, 0, Block.WHITE_TERRACOTTA);
            for (Move m : path.subList(path.size() - blind, path.size())) move(p, m);
            check.run(p);
        } finally {
            if (p != null) p.player.remove();
            polyp.profiles().setGlobal(before);
            instance.setBlock(blockX, FLOOR + 1, 0, Block.AIR);
            for (int x = -6; x <= 6; x++) instance.setBlock(x, FLOOR, 0, Block.AIR);
        }
    }

    private static List<Vec> velocities(FakePlayer p) {
        return p.sent(EntityVelocityPacket.class).stream()
                .filter(v -> v.entityId() == p.player.getEntityId()).map(EntityVelocityPacket::velocity).toList();
    }

    private static Check back(Move to, Vec velocity) {
        return p -> {
            assertTrue(p.player.getPosition().samePoint(to.pos()), "stands at " + p.player.getPosition());
            var teleports = p.sent(PlayerPositionAndLookPacket.class);
            assertEquals(1, teleports.size(), "one pull-back");
            assertTrue(teleports.getFirst().position().samePoint(to.pos()));
            List<Vec> sent = velocities(p);
            if (velocity == null) {
                assertEquals(List.of(), sent);
                return;
            }
            assertEquals(1, sent.size(), "one velocity");
            // the capture holds 1/8000 shorts
            assertEquals(velocity.x(), sent.getFirst().x(), 1.3e-4);
            assertEquals(velocity.y(), sent.getFirst().y(), 1.3e-4);
            assertEquals(velocity.z(), sent.getFirst().z(), 1.3e-4);
        };
    }

    private static final List<Move> WALK = List.of(ground(-2.8473467), ground(-2.5667302), ground(-2.2861135));
    private static final List<Move> JUMP = List.of(air(0.5, TOP + 0.2491871), air(0.5, TOP + 0.1707871),
            air(0.5, TOP + 0.0155551), air(0.5, TOP - 0.2149723));
    // off a two block ledge
    private static final List<Move> ONTO = List.of(air(1.8331, TOP + 0.7664), air(2.0212, TOP + 0.5358),
            air(2.2178, TOP + 0.2315), air(2.4223, TOP - 0.1451));
    private static final List<Move> BESIDE = List.of(air(1.2222, TOP + 0.5358), air(1.4189, TOP + 0.2315),
            air(1.6233, TOP - 0.1451), air(1.8348, TOP - 0.5926));

    @Test
    void aWalkKeepsItsMomentum() {
        replay("SbWalk", Preset.HYPIXEL, -2, 1, WALK, back(WALK.get(1), new Vec(1225 / 8000.0, -627 / 8000.0, 0)));
    }

    @Test
    void aGrazingFallGoesTwoBack() {
        replay("SbJump", Preset.HYPIXEL, 0, 1, JUMP, back(JUMP.get(1), new Vec(0, -2434 / 8000.0, 0)));
    }

    @Test
    void aClearFallGoesOneBack() {
        replay("SbOnto", Preset.HYPIXEL, 2, 1, ONTO, back(ONTO.get(2), new Vec(0.186, -0.4474, 0)));
    }

    @Test
    void aFallIntoTheSideGoesOneBack() {
        replay("SbSide", Preset.HYPIXEL, 2, 1, BESIDE, back(BESIDE.get(2), new Vec(0.1924, -0.5169, 0)));
    }

    @Test
    void mineMenStopsDead() {
        replay("SbMmc", Preset.MMC18, -2, 1, WALK, back(WALK.get(1), null));
        replay("SbMmcJ", Preset.MMC18, 0, 1, JUMP, back(JUMP.get(2), null));
    }

    @Test
    void movesInFlightAreNotAnswered() {
        List<Move> late = List.of(WALK.get(0), WALK.get(1), WALK.get(2), ground(-2.0054968));
        replay("SbFly", Preset.HYPIXEL, -2, 2, late, back(WALK.get(1), new Vec(1225 / 8000.0, -627 / 8000.0, 0)));
    }

    @Test
    void anAnsweredSetbackMovesOn() {
        replay("SbAns", Preset.HYPIXEL, -2, 1, WALK, p -> {
            Pos back = WALK.get(1).pos();
            // the client answers with its own view
            send(p, new ClientPlayerPositionAndRotationPacket(back.withView(0, 0), false, false));
            move(p, ground(-2.4393302));
            assertTrue(p.player.getPosition().samePoint(ground(-2.4393302).pos()), "walks on from " + p.player.getPosition());
            move(p, ground(-2.1));
            assertEquals(2, p.sent(PlayerPositionAndLookPacket.class).size(), "and is held out again");
        });
    }
}
