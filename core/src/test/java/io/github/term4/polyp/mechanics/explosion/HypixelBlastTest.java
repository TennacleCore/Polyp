package io.github.term4.polyp.mechanics.explosion;

import io.github.term4.polyp.MechanicsKeys;
import io.github.term4.polyp.MechanicsProfile;
import io.github.term4.polyp.presets.hypixel.Explosion;
import io.github.term4.polyp.testsupport.FakePlayer;
import io.github.term4.polyp.testsupport.HeadlessServerTest;
import net.minestom.server.coordinate.Pos;
import net.minestom.server.instance.Instance;
import net.minestom.server.network.packet.server.play.EntityVelocityPacket;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** Straight-down Hypixel blasts, captured 2026-12-13 (y shifted down 10, x/z moved). */
class HypixelBlastTest extends HeadlessServerTest {

    private static int wireY(double feetY, double centerY, String tag) {
        Instance inst = flatInstance(MechanicsProfile.builder().set(MechanicsKeys.EXPLOSION, Explosion.config()).build());
        FakePlayer victim = FakePlayer.connect(inst, new Pos(8.5, feetY, 8.5), "Hb" + tag);
        try {
            victim.sent.clear();
            new ExplosionSystem(polyp, null).explode(inst, new Pos(8.5, centerY, 8.5), 2.0f, null);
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
}
