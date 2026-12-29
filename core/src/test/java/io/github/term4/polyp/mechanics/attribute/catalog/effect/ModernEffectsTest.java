package io.github.term4.polyp.mechanics.attribute.catalog.effect;

import io.github.term4.polyp.api.event.mobs.EffectSpawnEvent;
import io.github.term4.polyp.mechanics.damage.DamageSnapshot;
import io.github.term4.polyp.mechanics.damage.types.generic.GenericDamage;
import io.github.term4.polyp.mechanics.explosion.ExplosionSystem;
import io.github.term4.polyp.mechanics.hunger.HungerSystem;
import io.github.term4.polyp.presets.vanilla.Vanilla;
import io.github.term4.polyp.testsupport.FakePlayer;
import io.github.term4.polyp.testsupport.HeadlessServerTest;
import net.minestom.server.MinecraftServer;
import net.minestom.server.coordinate.Pos;
import net.minestom.server.entity.EntityType;
import net.minestom.server.entity.LivingEntity;
import net.minestom.server.entity.attribute.Attribute;
import net.minestom.server.event.EventNode;
import net.minestom.server.event.entity.EntityTickEvent;
import net.minestom.server.instance.Instance;
import net.minestom.server.instance.block.Block;
import net.minestom.server.network.packet.server.play.EntityImpulsePacket;
import net.minestom.server.network.packet.server.play.ExplosionPacket;
import net.minestom.server.particle.Particle;
import net.minestom.server.potion.Potion;
import net.minestom.server.potion.PotionEffect;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ModernEffectsTest extends HeadlessServerTest {

    private static final AtomicInteger IDS = new AtomicInteger();

    @BeforeAll
    static void mechanics() {
        ExplosionSystem.install(polyp);
        HungerSystem.install(polyp);
    }

    private static LivingEntity mob(Instance inst, Pos at) {
        LivingEntity e = new LivingEntity(EntityType.ZOMBIE);
        e.setInstance(inst, at).join();
        return e;
    }

    private static List<EffectSpawnEvent> spawns(Runnable act) {
        List<EffectSpawnEvent> seen = new ArrayList<>();
        var node = EventNode.all("effect-spawns").addListener(EffectSpawnEvent.class, e -> {
            seen.add(e);
            e.setCancelled(true);
        });
        MinecraftServer.getGlobalEventHandler().addChild(node);
        try {
            act.run();
        } finally {
            MinecraftServer.getGlobalEventHandler().removeChild(node);
        }
        return seen;
    }

    @Test
    void healthBoostRaisesAndClamps() {
        LivingEntity e = mob(flatInstance(Vanilla.profile()), new Pos(8.5, 64, 8.5));
        try {
            e.addEffect(new Potion(PotionEffect.HEALTH_BOOST, 1, 200));
            assertEquals(28.0, e.getAttributeValue(Attribute.MAX_HEALTH), 1e-6);
            e.setHealth(28f);
            e.removeEffect(PotionEffect.HEALTH_BOOST);
            assertEquals(20.0, e.getAttributeValue(Attribute.MAX_HEALTH), 1e-6);
            assertEquals(20f, e.getHealth());
        } finally {
            e.remove();
        }
    }

    @Test
    void saturationFeedsEachTick() {
        FakePlayer p = FakePlayer.connect(flatInstance(Vanilla.profile()), new Pos(8.5, 64, 8.5), "Sat" + IDS.incrementAndGet());
        try {
            p.player.setFood(10);
            p.player.setFoodSaturation(0f);
            p.player.addEffect(new Potion(PotionEffect.SATURATION, 1, 20));
            MinecraftServer.getGlobalEventHandler().call(new EntityTickEvent(p.player));
            assertEquals(12, p.player.getFood());
            assertEquals(4f, p.player.getFoodSaturation(), 1e-6);
        } finally {
            p.player.remove();
        }
    }

    @Test
    void glowingKeepsTheAppsGlow() {
        LivingEntity e = mob(flatInstance(Vanilla.profile()), new Pos(8.5, 64, 8.5));
        try {
            e.addEffect(new Potion(PotionEffect.GLOWING, 0, 200));
            assertTrue(e.isGlowing());
            e.removeEffect(PotionEffect.GLOWING);
            assertFalse(e.isGlowing());
            e.setGlowing(true);
            e.addEffect(new Potion(PotionEffect.GLOWING, 0, 200));
            e.removeEffect(PotionEffect.GLOWING);
            assertTrue(e.isGlowing());
        } finally {
            e.remove();
        }
    }

    @Test
    void weavingSpinsOverSturdyTops() {
        Instance inst = flatInstance(Vanilla.profile());
        int webs = 0;
        for (int tries = 0; tries < 5 && webs == 0; tries++) {
            LivingEntity e = mob(inst, new Pos(8.5 + tries * 4, 64, 8.5));
            e.addEffect(new Potion(PotionEffect.WEAVING, 0, 200));
            e.kill();
            int found = 0;
            for (int x = -1; x <= 1; x++) for (int y = -1; y <= 1; y++) for (int z = -1; z <= 1; z++) {
                if (inst.getBlock(8 + tries * 4 + x, 64 + y, 8 + z).compare(Block.COBWEB)) {
                    assertEquals(0, y, "over stone only");
                    found++;
                }
            }
            assertTrue(found <= 3);
            webs = found;
            e.remove();
        }
        assertTrue(webs > 0);
    }

    @Test
    void oozingOffersTwoSlimes() {
        LivingEntity e = mob(flatInstance(Vanilla.profile()), new Pos(8.5, 64, 8.5));
        e.addEffect(new Potion(PotionEffect.OOZING, 0, 200));
        List<EffectSpawnEvent> seen = spawns(e::kill);
        e.remove();
        assertEquals(2, seen.size());
        assertEquals(EntityType.SLIME, seen.getFirst().type());
        assertEquals(64.5, seen.getFirst().position().y(), 1e-6);
    }

    @Test
    void infestedShedsFromHurtBodies() {
        LivingEntity e = mob(flatInstance(Vanilla.profile()), new Pos(8.5, 64, 8.5, 0f, 0f));
        try {
            e.addEffect(new Potion(PotionEffect.INFESTED, 0, 200));
            List<EffectSpawnEvent> seen = spawns(() -> {
                for (int i = 0; i < 200; i++) services.attributes().hurt(e, DamageSnapshot.of(e, GenericDamage.INSTANCE), 1f);
            });
            assertFalse(seen.isEmpty());
            assertTrue(seen.size() < 100);
            EffectSpawnEvent first = seen.getFirst();
            assertEquals(EntityType.SILVERFISH, first.type());
            assertEquals(64 + e.getBoundingBox().height() / 2, first.position().y(), 1e-6);
            assertEquals(0.3, first.velocity().length(), 1e-6);
            assertTrue(first.velocity().z() >= -1e-9, "within a quarter turn of the look");
        } finally {
            e.remove();
        }
    }

    @Test
    void windChargedBurstsAtDeath() {
        Instance inst = flatInstance(Vanilla.profile());
        FakePlayer near = FakePlayer.connect(inst, new Pos(8.5, 64, 10.5), "Wcd" + IDS.incrementAndGet());
        LivingEntity e = mob(inst, new Pos(8.5, 64, 8.5));
        try {
            e.addEffect(new Potion(PotionEffect.WIND_CHARGED, 0, 200));
            near.sent.clear();
            e.kill();
            ExplosionPacket burst = near.sent(ExplosionPacket.class).getFirst();
            assertEquals(Particle.GUST_EMITTER_LARGE, burst.particle());
            assertFalse(near.sent(EntityImpulsePacket.class).isEmpty());
            assertEquals(20f, near.player.getHealth());
        } finally {
            e.remove();
            near.player.remove();
        }
    }
}
