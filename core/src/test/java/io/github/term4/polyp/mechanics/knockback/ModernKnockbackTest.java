package io.github.term4.polyp.mechanics.knockback;

import io.github.term4.polyp.presets.vanilla.Knockback;
import io.github.term4.polyp.testsupport.HeadlessServerTest;
import net.minestom.server.coordinate.Pos;
import net.minestom.server.coordinate.Vec;
import net.minestom.server.entity.EntityType;
import net.minestom.server.entity.LivingEntity;
import net.minestom.server.entity.attribute.Attribute;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

/** 26.x {@code LivingEntity.knockback}, twice: the hurt push, then the sprint or Knockback push on what it left. b/s. */
class ModernKnockbackTest extends HeadlessServerTest {

    private static final double HURT = 0.4F;

    private Vec hit(double x, KnockbackConfig config, int extraLevel, double resistance) {
        LivingEntity target = grounded(new Pos(x, 64, 0));
        LivingEntity source = zombie(new Pos(x, 64, -1, 0f, 0f));
        target.getAttribute(Attribute.KNOCKBACK_RESISTANCE).setBaseValue(resistance);
        return new KnockbackCalculator(services)
                .compute(new KnockbackSnapshot(target, true, source, null, null, config, extraLevel));
    }

    private static LivingEntity grounded(Pos pos) {
        LivingEntity e = new LivingEntity(EntityType.ZOMBIE) {{ onGround = true; }};
        e.setInstance(instance, pos).join();
        return e;
    }

    @Test
    void airborneKeepsItsVertical() {
        LivingEntity target = zombie(new Pos(70, 64, 0));
        LivingEntity source = zombie(new Pos(70, 64, -1, 0f, 0f));
        Vec kb = new KnockbackCalculator(services)
                .compute(new KnockbackSnapshot(target, true, source, null, null, Knockback.melee(), 1));
        assertEquals(0.0, kb.y(), 1e-9);
        assertEquals((HURT / 2 + 0.5) * 20, kb.z(), 1e-6);
    }

    @Test
    void hurtPushAlone() {
        Vec kb = hit(60, Knockback.melee(), 0, 0);
        assertEquals(HURT * 20, kb.z(), 1e-6);
        assertEquals(0.4 * 20, kb.y(), 1e-6);
    }

    @Test
    void sprintHitHalvesTheFirstPush() {
        Vec kb = hit(62, Knockback.melee(), 1, 0);
        assertEquals((HURT / 2 + 0.5) * 20, kb.z(), 1e-6);
        assertEquals(0.4 * 20, kb.y(), 1e-6);
    }

    @Test
    void resistanceScales() {
        Vec kb = hit(64, Knockback.melee(), 0, 0.5);
        assertEquals(HURT * 0.5 * 20, kb.z(), 1e-6);
        assertEquals(HURT * 0.5 * 20, kb.y(), 1e-6);
    }

    @Test
    void scalesEachAxis() {
        KnockbackConfig half = KnockbackConfig.builder(Knockback.melee()).horizontalScale(0.5).verticalScale(1.5).build();
        assertEquals(0.5 * (HURT / 2 + 0.5) * 20, hit(72, half, 1, 0).z(), 1e-6);
        assertEquals(1.5 * 0.4 * 20, hit(74, half, 1, 0).y(), 1e-6);
        KnockbackConfig up = KnockbackConfig.builder(Knockback.melee()).horizontalScale(0.0).build();
        assertEquals(new Vec(0, 0.4 * 20, 0), hit(76, up, 1, 0));
    }

    @Test
    void fullResistanceIsNoPush() {
        assertNull(hit(66, Knockback.melee(), 1, 1.0));
    }

    @Test
    void overdamageGetsTheSecondPushOnly() {
        Vec kb = hit(68, Knockback.secondPushOnly(Knockback.melee()), 1, 0);
        assertEquals(0.5 * 20, kb.z(), 1e-6);
        assertEquals(0.4 * 20, kb.y(), 1e-6);
    }
}
