package io.github.term4.polyp.mechanics.projectile;

import io.github.term4.polyp.Polyp;
import io.github.term4.polyp.mechanics.projectile.entities.arrow.ArrowEntity;
import io.github.term4.polyp.mechanics.projectile.shootables.Ammo;
import io.github.term4.polyp.mechanics.projectile.types.Arrow;
import io.github.term4.polyp.mechanics.projectile.types.ProjectileType;
import io.github.term4.polyp.mechanics.projectile.types.SpectralArrow;
import io.github.term4.polyp.presets.vanilla.Projectiles;
import io.github.term4.polyp.testsupport.FakePlayer;
import io.github.term4.polyp.testsupport.HeadlessServerTest;
import net.minestom.server.coordinate.Pos;
import net.minestom.server.entity.LivingEntity;
import net.minestom.server.entity.PlayerHand;
import net.minestom.server.item.ItemStack;
import net.minestom.server.item.Material;
import net.minestom.server.potion.PotionEffect;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.function.Consumer;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ModernArrowTest extends HeadlessServerTest {

    private ArrowEntity fire(double x, ProjectileType type, Consumer<ArrowEntity> setup) {
        LivingEntity shooter = looseZombie();
        shooter.setInstance(instance, new Pos(x, 65, 100.5, 0f, 0f)).join();
        var snap = ProjectileSnapshot.of(shooter, type).withPower(1f)
                .withConfig(Projectiles.config()).withItem(ItemStack.of(Material.BOW));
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
