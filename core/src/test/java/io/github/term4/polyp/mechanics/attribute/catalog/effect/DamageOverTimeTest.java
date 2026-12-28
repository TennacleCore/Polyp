package io.github.term4.polyp.mechanics.attribute.catalog.effect;

import io.github.term4.polyp.testsupport.HeadlessServerTest;
import net.minestom.server.coordinate.Pos;
import net.minestom.server.entity.LivingEntity;
import net.minestom.server.entity.attribute.Attribute;
import net.minestom.server.potion.Potion;
import net.minestom.server.potion.PotionEffect;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class DamageOverTimeTest extends HeadlessServerTest {

    @Test
    void intervals() {
        assertEquals(25, Poison.INSTANCE.behavior().tickInterval(1));
        assertEquals(12, Poison.INSTANCE.behavior().tickInterval(2));
        assertEquals(1, Poison.INSTANCE.behavior().tickInterval(6));
        assertEquals(40, Wither.INSTANCE.behavior().tickInterval(1));
        assertEquals(1, Wither.INSTANCE.behavior().tickInterval(7));
    }

    @Test
    void poisonSparesTheLastHeart() {
        LivingEntity e = zombie(new Pos(0, 64, 80));
        e.setHealth(2f);
        tickWith(e, PotionEffect.POISON);
        assertEquals(1f, e.getHealth(), 1e-4);
        tickWith(e, PotionEffect.POISON);
        assertEquals(1f, e.getHealth(), 1e-4);
    }

    @Test
    void witherKills() {
        LivingEntity e = zombie(new Pos(0, 64, 82));
        e.setHealth(1f);
        tickWith(e, PotionEffect.WITHER);
        assertEquals(0f, e.getHealth(), 1e-4);
    }

    @Test
    void armorDoesNotHelp() {
        LivingEntity e = zombie(new Pos(0, 64, 84));
        e.getAttribute(Attribute.ARMOR).setBaseValue(20);
        e.setHealth(10f);
        tickWith(e, PotionEffect.WITHER);
        assertEquals(9f, e.getHealth(), 1e-4);
    }

    // amplifier 9: every tick; past the i-frames each time
    private void tickWith(LivingEntity e, PotionEffect effect) {
        e.addEffect(new Potion(effect, (byte) 9, 200));
        try {
            for (int i = 0; i < 25; i++) e.tick(0L);
        } finally {
            e.removeEffect(effect);
        }
    }
}
