package io.github.term4.polyp.mechanics.attribute;

import io.github.term4.polyp.MechanicsKeys;
import io.github.term4.polyp.MechanicsProfile;
import io.github.term4.polyp.mechanics.attribute.catalog.VanillaPotions;
import io.github.term4.polyp.presets.vanilla.Attributes;
import io.github.term4.polyp.testsupport.FakePlayer;
import io.github.term4.polyp.testsupport.HeadlessServerTest;
import net.minestom.server.coordinate.Pos;
import net.minestom.server.entity.Entity;
import net.minestom.server.entity.EntityType;
import net.minestom.server.entity.LivingEntity;
import net.minestom.server.entity.attribute.Attribute;
import net.minestom.server.event.EventListener;
import net.minestom.server.event.entity.EntityPotionAddEvent;
import net.minestom.server.instance.InstanceContainer;
import net.minestom.server.potion.Potion;
import net.minestom.server.potion.PotionEffect;
import net.minestom.server.potion.TimedPotion;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/** 26.4.1 {@code MobEffectInstance.update} and {@code downgradeToHiddenEffect}. */
class HiddenEffectsTest extends HeadlessServerTest {

    private InstanceContainer world;
    private LivingEntity mob;

    @BeforeEach
    void setUp() {
        world = flatInstance(MechanicsProfile.builder().set(MechanicsKeys.ATTRIBUTES, Attributes.config()).build());
        mob = new LivingEntity(EntityType.ZOMBIE);
        mob.setInstance(world, new Pos(0.5, 64, 0.5)).join();
    }

    private static void speed(LivingEntity e, int amplifier, int ticks) {
        VanillaPotions.addEffect(e, new Potion(PotionEffect.SPEED, amplifier, ticks));
    }

    private static void tick(Entity e, int ticks) {
        for (int i = 0; i < ticks; i++) e.tick(System.nanoTime() / 1_000_000);
    }

    private static void assertSpeed(LivingEntity e, int amplifier, int left) {
        TimedPotion t = e.getEffect(PotionEffect.SPEED);
        assertNotNull(t);
        assertEquals(amplifier, t.potion().amplifier());
        assertEquals(left, t.potion().duration() - (e.getAliveTicks() - t.startingTicks()));
    }

    @Test
    void weakerComesBack() {
        double base = mob.getAttributeValue(Attribute.MOVEMENT_SPEED);
        speed(mob, 0, 60);
        speed(mob, 1, 20);
        assertEquals(base * 1.4, mob.getAttributeValue(Attribute.MOVEMENT_SPEED), 1e-9);
        tick(mob, 19);
        assertSpeed(mob, 1, 1);
        tick(mob, 1);
        assertSpeed(mob, 0, 40);
        assertEquals(base * 1.2, mob.getAttributeValue(Attribute.MOVEMENT_SPEED), 1e-9);
        tick(mob, 40);
        assertNull(mob.getEffect(PotionEffect.SPEED));
        assertEquals(base, mob.getAttributeValue(Attribute.MOVEMENT_SPEED), 1e-9);
    }

    @Test
    void weakerLongerWaits() {
        speed(mob, 1, 20);
        speed(mob, 0, 60);
        assertSpeed(mob, 1, 20);
        tick(mob, 20);
        assertSpeed(mob, 0, 40);
    }

    @Test
    void weakerShorterIsLost() {
        speed(mob, 1, 20);
        speed(mob, 0, 10);
        assertTrue(HiddenEffects.under(mob, PotionEffect.SPEED).isEmpty());
        tick(mob, 20);
        assertNull(mob.getEffect(PotionEffect.SPEED));
    }

    @Test
    void threeDeep() {
        speed(mob, 0, 60);
        speed(mob, 1, 40);
        speed(mob, 2, 20);
        tick(mob, 20);
        assertSpeed(mob, 1, 20);
        tick(mob, 20);
        assertSpeed(mob, 0, 20);
    }

    @Test
    void infiniteComesBack() {
        speed(mob, 0, Potion.INFINITE_DURATION);
        speed(mob, 1, 20);
        tick(mob, 20);
        assertEquals(Potion.INFINITE_DURATION, mob.getEffect(PotionEffect.SPEED).potion().duration());
    }

    @Test
    void removalTakesAll() {
        speed(mob, 0, 60);
        speed(mob, 1, 20);
        mob.removeEffect(PotionEffect.SPEED);
        assertTrue(HiddenEffects.under(mob, PotionEffect.SPEED).isEmpty());
        speed(mob, 1, 20);
        mob.addEffect(new Potion(PotionEffect.SPEED, 0, 10));
        tick(mob, 10);
        assertNull(mob.getEffect(PotionEffect.SPEED));
    }

    @Test
    void refusedSwapKeepsTheActive() {
        speed(mob, 0, 60);
        var refuse = EventListener.of(EntityPotionAddEvent.class, e -> e.setCancelled(true));
        world.eventNode().addListener(refuse);
        speed(mob, 1, 20);
        world.eventNode().removeListener(refuse);
        assertSpeed(mob, 0, 60);
        assertTrue(HiddenEffects.under(mob, PotionEffect.SPEED).isEmpty());
    }

    @Test
    void coveredGappleRefills() {
        FakePlayer p = FakePlayer.connect(world, new Pos(2.5, 64, 2.5), "HiddenGapple");
        VanillaPotions.addEffect(p.player, new Potion(PotionEffect.ABSORPTION, 3, 20));
        p.player.setAdditionalHearts(1);
        VanillaPotions.addEffect(p.player, new Potion(PotionEffect.ABSORPTION, 0, 60));
        assertEquals(4, p.player.getAdditionalHearts());
        p.player.setAdditionalHearts(1);
        tick(p.player, 20);
        assertEquals(0, p.player.getEffect(PotionEffect.ABSORPTION).potion().amplifier());
        assertEquals(1, p.player.getAdditionalHearts(), "coming back is no refill");
    }

    @Test
    void legacyKeepsNothing() {
        LivingEntity z = zombie(new Pos(0, 64, 75));
        speed(z, 0, 60);
        speed(z, 1, 20);
        assertEquals(List.of(), HiddenEffects.under(z, PotionEffect.SPEED));
    }
}
