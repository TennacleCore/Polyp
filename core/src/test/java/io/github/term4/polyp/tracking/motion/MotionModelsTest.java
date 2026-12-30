package io.github.term4.polyp.tracking.motion;

import io.github.term4.polyp.testsupport.HeadlessServerTest;
import net.minestom.server.coordinate.Vec;
import net.minestom.server.instance.block.Block;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class MotionModelsTest extends HeadlessServerTest {

    @Test
    void bedsBounceInModern() {
        assertEquals(0, BounceModel.LEGACY.land(Block.RED_BED, -0.5, -0.2, 0.08, 0.98), 1e-9);
        // 0.4 of the step used: (0.4 * 0.08 + 0.5) * (1 - 0.4 * 0.02) * 0.75
        assertEquals(0.395808, BounceModel.MODERN.land(Block.RED_BED, -0.5, -0.2, 0.08, 0.98), 1e-9);
        assertEquals(0, BounceModel.MODERN.land(Block.STONE, -0.5, -0.2, 0.08, 0.98), 1e-9);
        assertEquals(0, BounceModel.MODERN.land(Block.SLIME_BLOCK, -0.08, 0, 0.08, 0.98), 1e-9, "a standing body's own gravity");
    }

    @Test
    void cutoffsPerEra() {
        Vec slow = new Vec(0.004, 0.004, 0.001);
        assertEquals(new Vec(0, 0, 0), NearZero.LEGACY.cut(slow));
        assertEquals(slow, NearZero.MODERN.cut(slow));
        assertEquals(new Vec(0.0029, 0, 0.0029), NearZero.MODERN.cut(new Vec(0.0029, 0.0029, 0.0029)), "x and z by their length");
    }

    @Test
    void jumpKeepsFasterRise() {
        assertEquals(0.42, JumpModel.LEGACY.takeoff(0.42, 0, 0.5, 0.9), 1e-9);
        assertEquals(0.9, JumpModel.MODERN.takeoff(0.42, 0, 1, 0.9), 1e-9);
        assertEquals(0.31, JumpModel.MODERN.takeoff(0.42, 0.1, 0.5, 0), 1e-9, "honey halves the jump, not the boost");
    }
}
