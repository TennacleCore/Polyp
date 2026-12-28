package io.github.term4.polyp.mechanics.projectile;

import io.github.term4.polyp.MechanicsKeys;
import io.github.term4.polyp.Polyp;
import io.github.term4.polyp.api.event.lightning.LightningHitEvent;
import io.github.term4.polyp.api.event.projectile.TridentReturnEvent;
import io.github.term4.polyp.mechanics.projectile.entities.arrow.ArrowEntity;
import io.github.term4.polyp.mechanics.projectile.shootables.Ammo;
import io.github.term4.polyp.mechanics.projectile.types.Arrow;
import io.github.term4.polyp.mechanics.projectile.types.ProjectileType;
import io.github.term4.polyp.mechanics.projectile.types.SpectralArrow;
import io.github.term4.polyp.mechanics.projectile.types.ThrownTrident;
import io.github.term4.polyp.mechanics.projectile.entities.arrow.TridentEntity;
import io.github.term4.polyp.mechanics.lightning.LightningBolt;
import io.github.term4.polyp.mechanics.lightning.LightningConfig;
import net.minestom.server.entity.EntityType;
import net.minestom.server.entity.attribute.Attribute;
import net.minestom.server.instance.Weather;
import net.minestom.server.instance.block.Block;
import net.minestom.server.component.DataComponents;
import net.minestom.server.item.component.EnchantmentList;
import net.minestom.server.item.enchant.Enchantment;
import io.github.term4.polyp.presets.vanilla.Projectiles;
import io.github.term4.polyp.testsupport.FakePlayer;
import io.github.term4.polyp.testsupport.HeadlessServerTest;
import io.github.term4.polyp.world.MechanicsWorld;
import net.minestom.server.MinecraftServer;
import net.minestom.server.coordinate.Pos;
import net.minestom.server.entity.LivingEntity;
import net.minestom.server.entity.PlayerHand;
import net.minestom.server.event.Event;
import net.minestom.server.event.EventNode;
import net.minestom.server.item.ItemStack;
import net.minestom.server.item.Material;
import net.minestom.server.potion.PotionEffect;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.function.Consumer;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ModernArrowTest extends HeadlessServerTest {

    private ArrowEntity fire(double x, ProjectileType type, Consumer<ArrowEntity> setup) {
        return fire(x, type, ItemStack.of(Material.BOW), setup);
    }

    private ArrowEntity fire(double x, ProjectileType type, ItemStack item, Consumer<ArrowEntity> setup) {
        LivingEntity shooter = looseZombie();
        shooter.setInstance(instance, new Pos(x, 65, 100.5, 0f, 0f)).join();
        var snap = ProjectileSnapshot.of(shooter, type).withPower(1f)
                .withConfig(Projectiles.config()).withItem(item);
        ArrowEntity arrow = (ArrowEntity) new ProjectileSystem(Polyp.getInstance(), Projectiles.config()).launch(snap);
        assertNotNull(arrow);
        setup.accept(arrow);
        awaitSpawn(arrow);
        for (int t = 1; t <= 40 && !arrow.isRemoved(); t++) arrow.tick(t * 50L);
        shooter.remove();
        return arrow;
    }

    @Test
    void spectralArrowGlows() {
        LivingEntity victim = zombie(new Pos(300.5, 65, 105.5));
        try {
            fire(300.5, SpectralArrow.INSTANCE, a -> {});
            var glow = victim.getActiveEffects().stream().filter(p -> p.potion().effect() == PotionEffect.GLOWING).findFirst();
            assertTrue(glow.isPresent());
            assertEquals(200, glow.get().potion().duration());
        } finally {
            victim.remove();
        }
    }

    @Test
    void piercingStopsAfterLevelPlusOne() {
        List<LivingEntity> line = List.of(zombie(new Pos(320.5, 65, 104.5)), zombie(new Pos(320.5, 65, 106.5)),
                zombie(new Pos(320.5, 65, 108.5)));
        line.forEach(z -> z.setHealth(20f));
        try {
            fire(320.5, Arrow.INSTANCE, a -> a.setPierceLevel(1));
            assertTrue(line.get(0).getHealth() < 20f);
            assertTrue(line.get(1).getHealth() < 20f);
            assertEquals(20f, line.get(2).getHealth());
        } finally {
            line.forEach(LivingEntity::remove);
        }
    }

    @Test
    void tridentStrikesOnce() {
        List<LivingEntity> line = List.of(zombie(new Pos(360.5, 65, 104.5)), zombie(new Pos(360.5, 65, 106.5)));
        line.forEach(z -> z.setHealth(20f));
        try {
            ArrowEntity trident = fire(360.5, ThrownTrident.INSTANCE, ItemStack.of(Material.TRIDENT), a -> {});
            float taken = 20f - line.get(0).getHealth();
            assertTrue(taken > 7f && taken <= 8f, "8 flat before the zombie's armor, not speed-scaled: " + taken);
            assertEquals(20f, line.get(1).getHealth());
            trident.remove();
        } finally {
            line.forEach(LivingEntity::remove);
        }
    }

    @Test
    void loyaltyComesBack() {
        ItemStack loyal = ItemStack.of(Material.TRIDENT).with(DataComponents.ENCHANTMENTS,
                new EnchantmentList(Enchantment.LOYALTY, 3));
        LivingEntity target = zombie(new Pos(380.5, 65, 104.5));
        LivingEntity shooter = looseZombie();
        shooter.setInstance(instance, new Pos(380.5, 65, 100.5, 0f, 0f)).join();
        try {
            var snap = ProjectileSnapshot.of(shooter, ThrownTrident.INSTANCE).withPower(1f)
                    .withConfig(Projectiles.config()).withItem(loyal);
            TridentEntity trident = (TridentEntity) new ProjectileSystem(Polyp.getInstance(), Projectiles.config()).launch(snap);
            assertNotNull(trident);
            awaitSpawn(trident);
            int t = 1;
            for (; t <= 20 && !trident.returning(); t++) trident.tick(t * 50L);
            assertTrue(trident.returning());
            for (int i = 0; i < 60 && !trident.isRemoved(); i++, t++) trident.tick(t * 50L);
            assertTrue(trident.isRemoved(), "a non-player owner takes it back on reaching it");
        } finally {
            shooter.remove();
            target.remove();
        }
    }

    @Test
    void returnEventKeepsIt() {
        ItemStack loyal = ItemStack.of(Material.TRIDENT).with(DataComponents.ENCHANTMENTS,
                new EnchantmentList(Enchantment.LOYALTY, 3));
        LivingEntity target = zombie(new Pos(560.5, 65, 104.5));
        LivingEntity shooter = looseZombie();
        shooter.setInstance(instance, new Pos(560.5, 65, 100.5, 0f, 0f)).join();
        EventNode<Event> keep = EventNode.all("test-return").addListener(TridentReturnEvent.class, e -> e.setCancelled(true));
        MinecraftServer.getGlobalEventHandler().addChild(keep);
        try {
            var snap = ProjectileSnapshot.of(shooter, ThrownTrident.INSTANCE).withPower(1f)
                    .withConfig(Projectiles.config()).withItem(loyal);
            TridentEntity trident = (TridentEntity) new ProjectileSystem(Polyp.getInstance(), Projectiles.config()).launch(snap);
            assertNotNull(trident);
            awaitSpawn(trident);
            for (int t = 1; t <= 40; t++) trident.tick(t * 50L);
            assertFalse(trident.returning());
            assertFalse(trident.isRemoved());
            trident.remove();
        } finally {
            MinecraftServer.getGlobalEventHandler().removeChild(keep);
            target.remove();
            shooter.remove();
        }
    }

    @Test
    void impalingHitsAquatic() {
        ItemStack impaling = ItemStack.of(Material.TRIDENT).with(DataComponents.ENCHANTMENTS,
                new EnchantmentList(Enchantment.IMPALING, 2));
        LivingEntity squid = new LivingEntity(EntityType.SQUID);
        squid.getAttribute(Attribute.MAX_HEALTH).setBaseValue(40);
        squid.setHealth(40f);
        squid.setInstance(instance, new Pos(400.5, 66.2, 104.5)).join();
        try {
            ArrowEntity trident = fire(400.5, ThrownTrident.INSTANCE, impaling, a -> {});
            assertEquals(40f - 13f, squid.getHealth(), 0.01f);
            trident.remove();
        } finally {
            squid.remove();
        }
    }

    @Test
    void channelingNeedsThunder() {
        ItemStack channeling = ItemStack.of(Material.TRIDENT).with(DataComponents.ENCHANTMENTS,
                new EnchantmentList(Enchantment.CHANNELING, 1));
        LivingEntity clear = zombie(new Pos(420.5, 65, 104.5));
        LivingEntity storm = zombie(new Pos(440.5, 65, 104.5));
        try {
            fire(420.5, ThrownTrident.INSTANCE, channeling, a -> {}).remove();
            assertTrue(bolts().isEmpty());
            instance.setWeather(Weather.THUNDER);
            fire(440.5, ThrownTrident.INSTANCE, channeling, a -> {}).remove();
            assertEquals(1, bolts().size());
            assertEquals(440.5, bolts().getFirst().getPosition().x(), 1e-6);
        } finally {
            instance.setWeather(Weather.CLEAR);
            bolts().forEach(LightningBolt::remove);
            clear.remove();
            storm.remove();
        }
    }

    @Test
    void boltBurnsAndHurts() {
        LivingEntity victim = zombie(new Pos(460.5, 64, 100.5));
        victim.setHealth(20f);
        LightningBolt bolt = new LightningBolt(LightningConfig.builder().extraFires(0).build(), null, LightningBolt.Cause.API);
        bolt.setInstance(instance, new Pos(461.5, 64, 100.5)).join();
        try {
            bolt.update(0);
            assertTrue(victim.getHealth() < 20f);
            assertTrue(victim.getFireTicks() > 0);
            assertTrue(instance.getBlock(461, 64, 100).compare(Block.FIRE));
        } finally {
            instance.setBlock(461, 64, 100, Block.AIR);
            bolt.remove();
            victim.remove();
        }
    }

    @Test
    void lightningRules() {
        ItemStack channeling = ItemStack.of(Material.TRIDENT).with(DataComponents.ENCHANTMENTS,
                new EnchantmentList(Enchantment.CHANNELING, 1));
        LivingEntity a = zombie(new Pos(480.5, 65, 104.5));
        LivingEntity b = zombie(new Pos(500.5, 64, 100.5));
        b.setHealth(20f);
        var profiles = Polyp.getInstance().profiles();
        EventNode<Event> spare = EventNode.all("test-spare").addListener(LightningHitEvent.class, e -> {
            if (e.getEntity() == b) e.setCancelled(true);
        });
        MinecraftServer.getGlobalEventHandler().addChild(spare);
        try {
            instance.setWeather(Weather.THUNDER);
            profiles.setInstance(instance, MechanicsKeys.LIGHTNING, LightningConfig.builder().enabled(false).build());
            fire(480.5, ThrownTrident.INSTANCE, channeling, t -> {}).remove();
            assertTrue(bolts().isEmpty());

            profiles.setInstance(instance, MechanicsKeys.LIGHTNING, LightningConfig.builder().fire(false).build());
            LightningBolt bolt = LightningBolt.summon(MechanicsWorld.of(b), new Pos(501.5, 64, 100.5), null,
                    LightningBolt.Cause.API);
            assertNotNull(bolt);
            bolt.update(0);
            assertEquals(20f, b.getHealth());
            assertEquals(0, b.getFireTicks());
            assertTrue(instance.getBlock(501, 64, 100).air());
        } finally {
            MinecraftServer.getGlobalEventHandler().removeChild(spare);
            profiles.setInstance(instance, MechanicsKeys.LIGHTNING, null);
            instance.setWeather(Weather.CLEAR);
            bolts().forEach(LightningBolt::remove);
            a.remove();
            b.remove();
        }
    }

    private static List<LightningBolt> bolts() {
        return instance.getEntities().stream().filter(e -> e instanceof LightningBolt && !e.isRemoved())
                .map(e -> (LightningBolt) e).toList();
    }

    @Test
    void offhandAmmoComesFirst() {
        FakePlayer p = FakePlayer.connect(instance, new Pos(340.5, 65, 100.5), "ArOffhand");
        try {
            p.player.getInventory().setItemStack(0, ItemStack.of(Material.ARROW, 5));
            p.player.setItemInHand(PlayerHand.OFF, ItemStack.of(Material.SPECTRAL_ARROW, 2));
            Ammo.Found found = Ammo.find(p.player, s -> s.material().key().value().endsWith("arrow"));
            assertNotNull(found);
            assertEquals(Material.SPECTRAL_ARROW, found.stack().material());
            found.consume(p.player, 1);
            assertEquals(1, p.player.getItemInHand(PlayerHand.OFF).amount());
        } finally {
            p.player.remove();
        }
    }
}
