package io.github.term4.polyp.util;

import io.github.term4.polyp.testsupport.FakePlayer;
import io.github.term4.polyp.testsupport.HeadlessServerTest;
import io.github.term4.polyp.tracking.motion.VelocityConfig;
import io.github.term4.polyp.tracking.motion.VelocityContext;
import net.minestom.server.coordinate.Pos;
import net.minestom.server.entity.attribute.Attribute;
import net.minestom.server.instance.Instance;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class BodyAttributesTest extends HeadlessServerTest {

    @Test
    void scaleGrowsBoxAndEye() {
        Instance inst = flatInstance(null);
        FakePlayer p = FakePlayer.connect(inst, new Pos(0.5, 64, 0.5), "BaScale");
        try {
            p.player.getAttribute(Attribute.SCALE).setBaseValue(2.0);
            assertEquals(3.6, p.player.getBoundingBox().height(), 1e-9);
            assertEquals(1.2, p.player.getBoundingBox().width(), 1e-9);
            assertEquals(3.24, p.player.getEyeHeight(), 1e-9);
        } finally {
            p.player.remove();
        }
    }

    @Test
    void gravityAndJumpFromAttributes() {
        Instance inst = flatInstance(null);
        FakePlayer p = FakePlayer.connect(inst, new Pos(0.5, 64, 2.5), "BaGravity");
        try {
            VelocityContext ctx = VelocityContext.of(p.player);
            assertEquals(0.08, VelocityConfig.DEFAULTS.aerodynamics(ctx).gravity(), 1e-9);
            assertEquals(0.41999998688697815, VelocityConfig.DEFAULTS.seed(ctx), 0);
            p.player.getAttribute(Attribute.GRAVITY).setBaseValue(0.04);
            p.player.getAttribute(Attribute.JUMP_STRENGTH).setBaseValue(0.5);
            assertEquals(0.04, VelocityConfig.DEFAULTS.aerodynamics(ctx).gravity(), 1e-9);
            assertEquals(0.5f, VelocityConfig.DEFAULTS.seed(ctx), 0);
        } finally {
            p.player.remove();
        }
    }
}
