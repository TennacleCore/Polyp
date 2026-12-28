package io.github.term4.polyp.mechanics.projectile.cloud;

import io.github.term4.polyp.Polyp;
import io.github.term4.polyp.api.event.projectile.CloudEffectEvent;
import io.github.term4.polyp.mechanics.projectile.ProjectileSnapshot;
import io.github.term4.polyp.mechanics.projectile.ProjectileSystem;
import io.github.term4.polyp.mechanics.projectile.entities.ProjectileEntity;
import io.github.term4.polyp.mechanics.projectile.types.LingeringPotion;
import io.github.term4.polyp.presets.vanilla.Projectiles;
import io.github.term4.polyp.testsupport.HeadlessServerTest;
import net.minestom.server.MinecraftServer;
import net.minestom.server.component.DataComponents;
import net.minestom.server.coordinate.Pos;
import net.minestom.server.entity.LivingEntity;
import net.minestom.server.event.Event;
import net.minestom.server.event.EventNode;
import net.minestom.server.item.ItemStack;
import net.minestom.server.item.Material;
import net.minestom.server.item.component.PotionContents;
import net.minestom.server.particle.Particle;
import net.minestom.server.potion.CustomPotionEffect;
import net.minestom.server.potion.PotionEffect;
import net.minestom.server.potion.PotionType;
import net.minestom.server.potion.TimedPotion;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PotionCloudTest extends HeadlessServerTest {

    private static final CustomPotionEffect SLOW = new CustomPotionEffect(PotionEffect.SLOWNESS, 0, 1800, false, true, true);

    private static CloudConfig vanilla() {
        return Projectiles.lingeringPotion().cloud.resolve(null);
    }

    private PotionCloud cloud(CloudConfig config, double x) {
        PotionCloud cloud = new PotionCloud(config, PotionCloud.scaled(List.of(SLOW), 0.25f), null, Particle.ENTITY_EFFECT);
        cloud.setInstance(instance, new Pos(x, 65, 100.5)).join();
        return cloud;
    }

    private static TimedPotion slowness(LivingEntity e) {
        return e.getActiveEffects().stream().filter(p -> p.potion().effect() == PotionEffect.SLOWNESS).findFirst().orElse(null);
    }

    @Test
    void appliesAfterWaitAndShrinks() {
        LivingEntity z = zombie(new Pos(500.5, 65, 101.5));
        PotionCloud c = cloud(vanilla(), 500.5);
        try {
            for (int t = 1; t < 10; t++) c.update(t);
            assertNotNull(z);
            assertTrue(slowness(z) == null, "nothing while waiting");
            for (int t = 10; t <= 10; t++) c.update(t);
            TimedPotion applied = slowness(z);
            assertNotNull(applied);
            assertEquals(450, applied.potion().duration(), "1800 at the lingering 0.25");
            assertEquals(3.0f - 0.005f - 0.5f, c.radius(), 1e-4f);
        } finally {
            c.remove();
            z.remove();
        }
    }

    @Test
    void effectEventSkips() {
        LivingEntity z = zombie(new Pos(540.5, 65, 101.5));
        PotionCloud c = cloud(vanilla(), 540.5);
        EventNode<Event> node = EventNode.all("test-cloud").addListener(CloudEffectEvent.class, e -> e.setCancelled(true));
        MinecraftServer.getGlobalEventHandler().addChild(node);
        try {
            for (int t = 1; t <= 10; t++) c.update(t);
            assertNull(slowness(z));
            assertEquals(3.0f - 0.005f, c.radius(), 1e-4f);
        } finally {
            MinecraftServer.getGlobalEventHandler().removeChild(node);
            c.remove();
            z.remove();
        }
    }

    @Test
    void fadesAway() {
        PotionCloud c = cloud(vanilla(), 520.5);
        int t = 0;
        while (!c.isRemoved() && t < 1000) c.update(++t);
        assertTrue(c.isRemoved());
        assertTrue(t <= 610, "shrunk below half a block by its 600 ticks: " + t);
    }

    @Test
    void behaviorStrengthensOverTime() {
        LivingEntity z = zombie(new Pos(540.5, 65, 100.5));
        CloudConfig rising = vanilla().toBuilder().radiusOnUse(0).behavior(new CloudBehavior() {
            @Override
            public List<CustomPotionEffect> effects(PotionCloud cloud, LivingEntity target, List<CustomPotionEffect> base) {
                return base.stream().map(e -> new CustomPotionEffect(e.id(), cloud.age() / 20, e.duration(),
                        e.isAmbient(), e.showParticles(), e.showIcon())).toList();
            }
        }).build();
        PotionCloud c = cloud(rising, 540.5);
        try {
            for (int t = 1; t <= 40; t++) c.update(t);
            TimedPotion applied = slowness(z);
            assertNotNull(applied);
            assertEquals(1, applied.potion().amplifier(), "the 30-tick application");
        } finally {
            c.remove();
            z.remove();
        }
    }

    @Test
    void thrownPotionLeavesCloud() {
        LivingEntity shooter = looseZombie();
        shooter.setInstance(instance, new Pos(560.5, 66, 100.5, 0f, 90f)).join();
        ItemStack potion = ItemStack.of(Material.LINGERING_POTION).with(DataComponents.POTION_CONTENTS, new PotionContents(PotionType.SLOWNESS));
        try {
            var snap = ProjectileSnapshot.of(shooter, LingeringPotion.INSTANCE).withConfig(Projectiles.config()).withItem(potion);
            ProjectileEntity thrown = new ProjectileSystem(Polyp.getInstance(), Projectiles.config()).launch(snap);
            assertNotNull(thrown);
            awaitSpawn(thrown);
            for (int t = 1; t <= 60 && !thrown.isRemoved(); t++) thrown.tick(t * 50L);
            assertTrue(thrown.isRemoved());
            var cloud = instance.getEntities().stream().filter(e -> e instanceof PotionCloud).findFirst();
            assertTrue(cloud.isPresent());
            assertFalse(((PotionCloud) cloud.get()).effects().isEmpty());
            cloud.get().remove();
        } finally {
            shooter.remove();
        }
    }
}
