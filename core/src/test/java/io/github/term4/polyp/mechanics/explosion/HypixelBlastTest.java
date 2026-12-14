package io.github.term4.polyp.mechanics.explosion;

import io.github.term4.polyp.MechanicsKeys;
import io.github.term4.polyp.MechanicsProfile;
import io.github.term4.polyp.presets.hypixel.Explosion;
import io.github.term4.polyp.testsupport.FakePlayer;
import io.github.term4.polyp.testsupport.HeadlessServerTest;
import net.minestom.server.coordinate.Pos;
import net.minestom.server.instance.Instance;
import net.minestom.server.instance.block.Block;
import net.minestom.server.network.packet.server.play.EntityVelocityPacket;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** Straight-down Hypixel blasts, captured 2026-12-13 (y shifted down 10, x/z moved). */
class HypixelBlastTest extends HeadlessServerTest {

    private static int wireY(double feetY, double centerY, String tag) {
        return wireY(Explosion.config(), new Pos(8.5, feetY, 8.5), new Pos(8.5, centerY, 8.5), false, tag);
    }

    // the capture's 3-tall wool pillar, here glass, one block west of the victim's column
    private static int wireY(ExplosionConfig config, Pos feet, Pos center, boolean pillar, String tag) {
        return wireY(config, feet, center, pillar, false, tag);
    }

    private static int wireY(ExplosionConfig config, Pos feet, Pos center, boolean pillar, boolean ladder, String tag) {
        Instance inst = flatInstance(MechanicsProfile.builder().set(MechanicsKeys.EXPLOSION, config).build());
        if (pillar) for (int y = 70; y <= 72; y++) inst.setBlock(7, y, 8, Block.GLASS);
        if (ladder) inst.setBlock(8, 70, 8, Block.LADDER);
        FakePlayer victim = FakePlayer.connect(inst, feet, "Hb" + tag);
        try {
            victim.sent.clear();
            new ExplosionSystem(polyp, null).explode(inst, center, 2.0f, null);
            EntityVelocityPacket v = victim.sent(EntityVelocityPacket.class).getFirst();
            return (int) Math.round(v.velocity().y() * 8000);
        } finally {
            victim.player.remove();
        }
    }

    @Test
    void standingOnIt() {
        assertEquals(13160, wireY(70, 70.62000274658203, "s"), 1);
    }

    @Test
    void fallingOntoIt() {
        assertEquals(13713, wireY(70.4807108763317, 70.82418823242188, "f"), 1);
    }

    @Test
    void justUnderTheFeet() {
        assertEquals(10947, wireY(71.16610926093821, 71.04000091552734, "u"), 1);
    }

    @Test
    void wellUnderTheFeet() {
        assertEquals(9358, wireY(71.24918707874468, 70.32820129394531, "w"), 1);
    }

    private static final Pos PILLAR_EDGE = new Pos(8.29470536607, 73, 8.513116121929917);
    private static final Pos BESIDE_PILLAR = new Pos(8.294677734375, 70.35888671875, 8.5131161212921143);

    @Test
    void pillarEdgeShadowsEdgeRays() {
        assertEquals(5736, wireY(Explosion.config(), PILLAR_EDGE, BESIDE_PILLAR, true, "p"), 1);
    }

    // ladder drill 2026-12-14 (y down 9): the same depth, a ladder under the feet vs blown away
    @Test
    void ladderUnderFeetKeepsFull() {
        assertEquals(13389, wireY(Explosion.config(), new Pos(8.38147946977803, 71.29751718636449, 8.41977110734758),
                new Pos(8.38147735595703, 70.79251861572266, 8.419769287109375), false, true, "l"), 1);
    }

    @Test
    void airUnderFeetHalves() {
        assertEquals(10189, wireY(Explosion.config(), new Pos(8.21388090905306, 71.28374786423342, 8.18817443291371),
                new Pos(8.21388244628906, 70.77874755859375, 8.211734771728516), false, false, "a"), 1);
    }

    @Test
    void centeredGridSeesPastPillar() {
        ExplosionConfig centered = Explosion.config().toBuilder().exposureGrid(ExplosionExposure.Grid.CENTERED).build();
        assertEquals(5918, wireY(centered, PILLAR_EDGE, BESIDE_PILLAR, true, "c"), 1);
    }
}
