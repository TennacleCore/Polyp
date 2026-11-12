package test.presets;

import io.github.term4.polyp.MechanicsKeys;
import io.github.term4.polyp.MechanicsProfile;
import io.github.term4.polyp.mechanics.explosion.ExplosionSystem;
import io.github.term4.polyp.mechanics.projectile.ProjectileConfig;
import io.github.term4.polyp.mechanics.projectile.ProjectileSnapshot;
import io.github.term4.polyp.mechanics.projectile.ProjectileSystem;
import io.github.term4.polyp.mechanics.projectile.entities.FireballEntity;
import io.github.term4.polyp.mechanics.projectile.types.Fireball;
import io.github.term4.polyp.presets.Preset;
import io.github.term4.polyp.testsupport.FakePlayer;
import io.github.term4.polyp.testsupport.HeadlessServerTest;
import net.minestom.server.coordinate.Point;
import net.minestom.server.coordinate.Pos;
import net.minestom.server.entity.EquipmentSlot;
import net.minestom.server.item.ItemStack;
import net.minestom.server.item.Material;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Hypixel Bed Wars, captured 2026-11-11 in Bed Wars armor: an enemy fireball into the body costs vanilla's 6.0
 * through armor (11 points: 3.36, 13 points: 2.88), and the blast a tick later adds nothing.
 */
class HypixelFireballHitTest extends HeadlessServerTest {

    @BeforeAll
    static void installExplosions() {
        ExplosionSystem.install(polyp);
    }

    private static float directHit(double x, Material legs, Material boots) {
        FakePlayer shooter = FakePlayer.connect(instance, new Pos(x, 100, 10.5, 0f, 0f), "FbHitA" + (int) x);
        FakePlayer victim = FakePlayer.connect(instance, new Pos(x, 100, 16.5, 180f, 0f), "FbHitB" + (int) x);
        try {
            victim.player.setEquipment(EquipmentSlot.HELMET, ItemStack.of(Material.LEATHER_HELMET));
            victim.player.setEquipment(EquipmentSlot.CHESTPLATE, ItemStack.of(Material.LEATHER_CHESTPLATE));
            victim.player.setEquipment(EquipmentSlot.LEGGINGS, ItemStack.of(legs));
            victim.player.setEquipment(EquipmentSlot.BOOTS, ItemStack.of(boots));
            ProjectileConfig cfg = polyp.profiles().resolve(shooter.player, MechanicsKeys.PROJECTILES);
            FireballEntity fb = (FireballEntity) new ProjectileSystem(polyp, cfg)
                    .launch(ProjectileSnapshot.of(shooter.player, Fireball.INSTANCE).withConfig(cfg));
            assertNotNull(fb);
            awaitSpawn(fb);
            Point center = null;
            for (int t = 1; t <= 30 && !fb.isRemoved(); t++) { center = fb.getPosition(); fb.tick(t * 50L); }
            assertTrue(fb.isRemoved(), "it hit the victim");
            float afterContact = victim.player.getHealth();
            fb.detonate(instance, center, victim.player); // the scheduled next-tick blast
            assertEquals(afterContact, victim.player.getHealth(), 0.001f, "the blast lands inside the hurt window");
            return 20f - victim.player.getHealth();
        } finally {
            shooter.player.remove();
            victim.player.remove();
        }
    }

    @Test
    void directHitCostsArmoredSix() {
        MechanicsProfile globalBefore = polyp.profiles().global();
        MechanicsProfile instanceBefore = polyp.profiles().instance(instance);
        try {
            polyp.profiles().setGlobal(Preset.HYPIXEL_BEDWARS.profile());
            polyp.profiles().setInstance(instance, null);
            assertEquals(3.36f, directHit(1000.5, Material.IRON_LEGGINGS, Material.IRON_BOOTS), 0.001f, "11 armor points");
            assertEquals(2.88f, directHit(1010.5, Material.DIAMOND_LEGGINGS, Material.DIAMOND_BOOTS), 0.001f, "13 armor points");
        } finally {
            polyp.profiles().setInstance(instance, instanceBefore);
            polyp.profiles().setGlobal(globalBefore);
        }
    }
}
