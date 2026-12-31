package io.github.term4.polyp.mechanics.projectile.shootables;

import io.github.term4.polyp.Polyp;
import io.github.term4.polyp.api.event.projectile.CrossbowLoadEvent;
import io.github.term4.polyp.mechanics.projectile.ProjectileSystem;
import io.github.term4.polyp.mechanics.projectile.entities.FireworkEntity;
import net.minestom.server.MinecraftServer;
import net.minestom.server.entity.LivingEntity;
import net.minestom.server.event.Event;
import net.minestom.server.event.EventNode;
import net.minestom.server.item.component.FireworkExplosion;
import net.minestom.server.item.component.FireworkList;
import io.github.term4.polyp.mechanics.projectile.entities.arrow.ArrowEntity;
import io.github.term4.polyp.presets.vanilla.Projectiles;
import io.github.term4.polyp.testsupport.FakePlayer;
import io.github.term4.polyp.testsupport.HeadlessServerTest;
import io.github.term4.polyp.util.Directions;
import net.minestom.server.component.DataComponents;
import net.minestom.server.coordinate.Pos;
import net.minestom.server.entity.GameMode;
import net.minestom.server.entity.Player;
import net.minestom.server.entity.PlayerHand;
import net.minestom.server.entity.metadata.projectile.AbstractArrowMeta;
import net.minestom.server.item.ItemStack;
import net.minestom.server.item.Material;
import net.minestom.server.item.component.EnchantmentList;
import net.minestom.server.item.enchant.Enchantment;
import net.minestom.server.network.NetworkBuffer;
import net.minestom.server.registry.RegistryKey;
import org.junit.jupiter.api.Test;

import java.util.Comparator;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CrossbowTest extends HeadlessServerTest {

    private static ItemStack crossbow(Map<RegistryKey<Enchantment>, Integer> enchants) {
        return ItemStack.of(Material.CROSSBOW).with(DataComponents.ENCHANTMENTS, new EnchantmentList(enchants));
    }

    @Test
    void quickChargeShortensCharge() {
        CrossbowConfig c = Projectiles.crossbow();
        assertEquals(25, c.chargeTicks().applyAsInt(ItemStack.of(Material.CROSSBOW)));
        assertEquals(20, c.chargeTicks().applyAsInt(crossbow(Map.of(Enchantment.QUICK_CHARGE, 1))));
        assertEquals(10, c.chargeTicks().applyAsInt(crossbow(Map.of(Enchantment.QUICK_CHARGE, 3))));
    }

    @Test
    void rocketBursts() {
        Player p = FakePlayer.connect(instance, new Pos(420.5, 65, 100.5, 0f, 0f), "XbowRocket").player;
        LivingEntity near = zombie(new Pos(420.5, 65, 106.5));
        LivingEntity far = zombie(new Pos(427.5, 65, 106.5));
        near.setHealth(20f);
        far.setHealth(20f);
        Crossbow bow = new Crossbow(Projectiles.crossbow());
        ProjectileSystem system = new ProjectileSystem(Polyp.getInstance(), Projectiles.config());
        try {
            var star = new FireworkExplosion(FireworkExplosion.Shape.SMALL_BALL, List.of(), List.of(), false, false);
            ItemStack rocket = ItemStack.of(Material.FIREWORK_ROCKET)
                    .with(DataComponents.FIREWORKS, new FireworkList(1, List.of(star, star)));
            p.setItemInMainHand(ItemStack.of(Material.CROSSBOW));
            bow.fire(p, PlayerHand.MAIN, p.getItemInMainHand(), List.of(rocket), system);
            FireworkEntity flying = (FireworkEntity) instance.getEntities().stream()
                    .filter(e -> e instanceof FireworkEntity f && f.getShooter() == p).findFirst().orElseThrow();
            awaitSpawn(flying);
            for (int t = 1; t <= 40 && !flying.isRemoved(); t++) flying.tick(t * 50L);
            assertTrue(flying.isRemoved());
            float taken = 20f - near.getHealth();
            assertTrue(taken > 0f && taken <= 9f, "5 + 2 per star at most: " + taken);
            assertEquals(20f, far.getHealth(), "past the 5-block burst");
        } finally {
            p.remove();
            near.remove();
            far.remove();
        }
    }

    @Test
    void loadEvent() {
        Player p = FakePlayer.connect(instance, new Pos(440.5, 65, 100.5, 0f, 0f), "XbowLoad").player;
        Crossbow bow = new Crossbow(Projectiles.crossbow());
        ProjectileSystem system = new ProjectileSystem(Polyp.getInstance(), Projectiles.config());
        EventNode<Event> node = EventNode.all("test-xbow").addListener(CrossbowLoadEvent.class, e -> {
            e.rounds().subList(1, e.rounds().size()).clear();
            e.consume(false);
        });
        MinecraftServer.getGlobalEventHandler().addChild(node);
        try {
            p.getInventory().setItemStack(1, ItemStack.of(Material.ARROW, 4));
            p.setItemInMainHand(crossbow(Map.of(Enchantment.MULTISHOT, 1)));
            assertTrue(bow.load(p, PlayerHand.MAIN, p.getItemInMainHand(), system));
            assertEquals(1, p.getItemInMainHand().get(DataComponents.CHARGED_PROJECTILES, List.of()).size());
            assertEquals(4, p.getInventory().getItemStack(1).amount());
        } finally {
            MinecraftServer.getGlobalEventHandler().removeChild(node);
            p.remove();
        }
    }

    @Test
    void multishotVolley() {
        Player p = FakePlayer.connect(instance, new Pos(400.5, 65, 100.5, 0f, 0f), "XbowVolley").player;
        p.setGameMode(GameMode.SURVIVAL);
        Crossbow bow = new Crossbow(Projectiles.crossbow());
        ProjectileSystem system = new ProjectileSystem(Polyp.getInstance(), Projectiles.config());
        try {
            p.setItemInMainHand(crossbow(Map.of(Enchantment.MULTISHOT, 1, Enchantment.PIERCING, 2)));
            p.getInventory().setItemStack(9, ItemStack.of(Material.ARROW, 5));
            assertTrue(bow.load(p, PlayerHand.MAIN, p.getItemInMainHand(), system));
            List<ItemStack> load = p.getItemInMainHand().get(DataComponents.CHARGED_PROJECTILES, List.of());
            assertEquals(3, load.size());
            assertEquals(4, p.getInventory().getItemStack(9).amount(), "only the center round costs an arrow");
            assertDoesNotThrow(() -> NetworkBuffer.makeArray(ItemStack.NETWORK_TYPE, p.getItemInMainHand(), MinecraftServer.getRegistries()));

            bow.fire(p, PlayerHand.MAIN, p.getItemInMainHand(), load, system);
            assertTrue(p.getItemInMainHand().get(DataComponents.CHARGED_PROJECTILES, List.of()).isEmpty());
            List<ArrowEntity> volley = instance.getEntities().stream()
                    .filter(e -> e instanceof ArrowEntity a && a.getShooter() == p).map(e -> (ArrowEntity) e)
                    .sorted(Comparator.comparingDouble(a -> Directions.yaw(a.velocityBt()))).toList();
            assertEquals(3, volley.size());
            float center = Directions.yaw(volley.get(1).velocityBt());
            assertEquals(10f, center - Directions.yaw(volley.get(0).velocityBt()), 1.5f);
            assertEquals(10f, Directions.yaw(volley.get(2).velocityBt()) - center, 1.5f);
            for (ArrowEntity a : volley) {
                assertTrue(((AbstractArrowMeta) a.getEntityMeta()).isCritical());
                assertEquals(2, a.pierceLevel());
            }
            assertEquals(1, volley.stream().filter(a -> a.pickup() == ArrowEntity.Pickup.ALLOWED).count());
            volley.forEach(ArrowEntity::remove);
        } finally {
            p.remove();
        }
    }
}
