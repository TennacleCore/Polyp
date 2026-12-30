package io.github.term4.polyp.mechanics.projectile.shootables;

import io.github.term4.polyp.MechanicsKeys;
import io.github.term4.polyp.Polyp;
import io.github.term4.polyp.mechanics.projectile.ProjectileSnapshot;
import io.github.term4.polyp.mechanics.projectile.ProjectileSystem;
import io.github.term4.polyp.mechanics.projectile.entities.FireworkEntity;
import io.github.term4.polyp.mechanics.projectile.types.FireworkRocket;
import io.github.term4.polyp.presets.vanilla.Projectiles;
import io.github.term4.polyp.testsupport.FakePlayer;
import net.minestom.server.network.packet.server.play.EntityVelocityPacket;
import net.minestom.server.instance.Instance;
import io.github.term4.polyp.presets.vanilla.Vanilla;
import io.github.term4.polyp.testsupport.HeadlessServerTest;
import io.github.term4.polyp.tracking.motion.MotionTracker;
import net.minestom.server.component.DataComponents;
import net.minestom.server.coordinate.Pos;
import net.minestom.server.coordinate.Vec;
import net.minestom.server.entity.LivingEntity;
import net.minestom.server.entity.Player;
import net.minestom.server.entity.PlayerHand;
import net.minestom.server.event.Event;
import net.minestom.server.event.EventNode;
import net.minestom.server.event.player.PlayerUseItemEvent;
import net.minestom.server.event.player.PlayerUseItemOnBlockEvent;
import net.minestom.server.instance.block.Block;
import net.minestom.server.instance.block.BlockFace;
import net.minestom.server.item.ItemStack;
import net.minestom.server.item.Material;
import net.minestom.server.item.component.FireworkExplosion;
import net.minestom.server.item.component.FireworkList;
import org.jetbrains.annotations.NotNull;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RocketUseTest extends HeadlessServerTest {

    private static final FireworkExplosion STAR = new FireworkExplosion(FireworkExplosion.Shape.SMALL_BALL,
            List.of(), List.of(), false, false);

    private static ItemStack rocket(int stars) {
        return ItemStack.of(Material.FIREWORK_ROCKET).with(DataComponents.FIREWORKS,
                new FireworkList(1, stars == 0 ? List.of() : List.of(STAR)));
    }

    private static FireworkEntity flying(Player p) {
        return (FireworkEntity) instance.getEntities().stream()
                .filter(e -> e instanceof FireworkEntity f && f.getShooter() == p && !f.isRemoved())
                .findFirst().orElseThrow();
    }

    private static EventNode<@NotNull Event> rocketUse(ProjectileSystem system) {
        EventNode<@NotNull Event> node = EventNode.all("test:rocket");
        new RocketUse().install(node, system);
        return node;
    }

    @Test
    void starlessSlidesOnWall() {
        for (int x = 459; x <= 461; x++) for (int y = 64; y <= 67; y++) instance.setBlock(x, y, 103, Block.STONE);
        LivingEntity shooter = zombie(new Pos(460.5, 64, 99.5));
        ProjectileSystem system = new ProjectileSystem(Polyp.getInstance(), Projectiles.config());
        try {
            FireworkEntity plain = launch(system, shooter, rocket(0));
            for (int t = 1; t <= 5; t++) plain.tick(t * 50L);
            assertFalse(plain.isRemoved(), "a starless rocket waits out its fuse");
            assertTrue(plain.getPosition().z() < 103);
            assertEquals(0.5, plain.velocityBt().z(), 1e-9);
            plain.remove();

            FireworkEntity starred = launch(system, shooter, rocket(1));
            for (int t = 1; t <= 5 && !starred.isRemoved(); t++) starred.tick(t * 50L);
            assertTrue(starred.isRemoved(), "a star bursts on the wall");
        } finally {
            for (int x = 459; x <= 461; x++) for (int y = 64; y <= 67; y++) instance.setBlock(x, y, 103, Block.AIR);
            shooter.remove();
        }
    }

    // FireworkRocketEntity overrides calculateHorizontalHurtKnockbackDirection: away from the rocket, one push
    @Test
    void burstPushesFromRocket() {
        Instance inst = flatInstance(Vanilla.profile());
        FakePlayer shooter = FakePlayer.connect(inst, new Pos(8.5, 64, 4.5), "Rs" + System.nanoTime() % 100000);
        FakePlayer victim = FakePlayer.connect(inst, new Pos(8.5, 64, 10.5), "Rv" + System.nanoTime() % 100000);
        try {
            victim.player.refreshOnGround(true);
            ItemStack item = rocket(1);
            var snap = ProjectileSnapshot.of(shooter.player, FireworkRocket.INSTANCE).withConfig(Projectiles.config())
                    .withItem(item).withSpawnPos(new Pos(8.85, 65, 8.5)).withVelocity(new Vec(0, 0, 0.5));
            FireworkEntity f = (FireworkEntity) new ProjectileSystem(Polyp.getInstance(), Projectiles.config()).launch(snap);
            assertNotNull(f);
            f.setRocket(item);
            awaitSpawn(f);
            victim.sent.clear();
            for (int t = 1; t <= 10 && !f.isRemoved(); t++) f.tick(t * 50L);
            assertTrue(f.isRemoved(), "the rocket burst");
            Pos at = f.getPosition();
            inst.tick(System.currentTimeMillis());
            Vec v = victim.sent(EntityVelocityPacket.class).stream()
                    .filter(p -> p.entityId() == victim.player.getEntityId()).findFirst().orElseThrow().velocity();
            Vec away = victim.player.getPosition().sub(at).asVec().withY(0).normalize();
            assertEquals(0.2184, Math.hypot(v.x(), v.z()), 1e-3, "one 0.4 push, halved by the ground");
            assertTrue(Math.abs(away.x()) > 0.1, "an off-center burst");
            assertEquals(away.x() / away.z(), v.x() / v.z(), 1e-3);
        } finally {
            shooter.player.remove();
            victim.player.remove();
        }
    }

    private FireworkEntity launch(ProjectileSystem system, LivingEntity shooter, ItemStack item) {
        var snap = ProjectileSnapshot.of(shooter, FireworkRocket.INSTANCE).withConfig(Projectiles.config()).withItem(item)
                .withSpawnPos(new Pos(460.5, 65, 101.5)).withVelocity(new Vec(0, 0, 0.5));
        FireworkEntity f = (FireworkEntity) system.launch(snap);
        assertNotNull(f);
        f.setRocket(item);
        awaitSpawn(f);
        return f;
    }

    @Test
    void blockLaunchClimbs() {
        Player p = FakePlayer.connect(instance, new Pos(480.5, 64, 100.5), "RocketClimb").player;
        Polyp.getInstance().profiles().setPlayer(p, MechanicsKeys.PROJECTILES, Projectiles.config());
        ProjectileSystem system = new ProjectileSystem(Polyp.getInstance(), Projectiles.config());
        try {
            p.setItemInMainHand(rocket(0).withAmount(2));
            rocketUse(system).call(new PlayerUseItemOnBlockEvent(p, PlayerHand.MAIN, p.getItemInMainHand(),
                    new Pos(480, 63, 102), new Vec(0.5, 1, 0.5), BlockFace.TOP));
            assertEquals(1, p.getItemInMainHand().amount());
            FireworkEntity f = flying(p);
            assertEquals(64.15, f.getPosition().y(), 1e-6);
            double before = f.getPosition().y();
            f.tick(50L);
            f.tick(100L);
            assertTrue(f.velocityBt().y() > 0.1, "rises a little faster each tick: " + f.velocityBt().y());
            assertTrue(f.getPosition().y() > before);
            f.remove();
        } finally {
            p.remove();
        }
    }

    @Test
    void rideBoostsTracked() {
        Player p = FakePlayer.connect(instance, new Pos(520.5, 70, 100.5, 45f, -10f), "RocketBoost").player;
        Polyp.getInstance().profiles().setPlayer(p, MechanicsKeys.PROJECTILES, Projectiles.config());
        ProjectileSystem system = new ProjectileSystem(Polyp.getInstance(), Projectiles.config());
        try {
            p.setFlyingWithElytra(true);
            MotionTracker.push(p, new Vec(0.3, -0.1, 0.2));
            p.setItemInMainHand(rocket(1));
            rocketUse(system).call(new PlayerUseItemEvent(p, PlayerHand.MAIN, p.getItemInMainHand(), 0));
            Vec before = MotionTracker.trackedMotion(p);
            flying(p).tick(50L);
            Vec look = p.getPosition().direction();
            Vec want = before.add(look.mul(0.1).add(look.mul(1.5).sub(before).mul(0.5)));
            Vec got = MotionTracker.trackedMotion(p);
            assertEquals(want.x(), got.x(), 1e-9);
            assertEquals(want.y(), got.y(), 1e-9);
            assertEquals(want.z(), got.z(), 1e-9);
        } finally {
            p.remove();
        }
    }

    @Test
    void ridingIntoABodyBursts() {
        Player p = FakePlayer.connect(instance, new Pos(540.5, 70, 100.5, 0f, 0f), "RocketRam").player;
        Polyp.getInstance().profiles().setPlayer(p, MechanicsKeys.PROJECTILES, Projectiles.config());
        ProjectileSystem system = new ProjectileSystem(Polyp.getInstance(), Projectiles.config());
        LivingEntity target = zombie(new Pos(540.5, 69.5, 101.6));
        try {
            p.setFlyingWithElytra(true);
            p.setItemInMainHand(rocket(1));
            rocketUse(system).call(new PlayerUseItemEvent(p, PlayerHand.MAIN, p.getItemInMainHand(), 0));
            FireworkEntity f = flying(p);
            assertTrue(f.fuse() > 3);
            f.tick(50L);
            assertTrue(f.isRemoved(), "the boost carries the ray into the zombie");
            assertTrue(target.getHealth() < 20f);
        } finally {
            target.remove();
            p.remove();
        }
    }

    @Test
    void elytraRideBurstsOnHolder() {
        Player p = FakePlayer.connect(instance, new Pos(500.5, 70, 100.5), "RocketRide").player;
        Polyp.getInstance().profiles().setPlayer(p, MechanicsKeys.PROJECTILES, Projectiles.config());
        ProjectileSystem system = new ProjectileSystem(Polyp.getInstance(), Projectiles.config());
        try {
            p.setHealth(20f);
            p.setFlyingWithElytra(true);
            p.setItemInMainHand(rocket(1));
            rocketUse(system).call(new PlayerUseItemEvent(p, PlayerHand.MAIN, p.getItemInMainHand(), 0));
            FireworkEntity f = flying(p);
            assertEquals(p, f.holder());
            p.teleport(new Pos(503.5, 72, 100.5)).join();
            for (int t = 1; t <= 40 && !f.isRemoved(); t++) {
                f.tick(t * 50L);
                if (!f.isRemoved()) assertEquals(p.getPosition().asVec(), f.getPosition().asVec());
            }
            assertTrue(f.isRemoved());
            assertEquals(13f, p.getHealth(), 0.01f, "the whole 5 + 2 per star");
        } finally {
            p.remove();
        }
    }
}
