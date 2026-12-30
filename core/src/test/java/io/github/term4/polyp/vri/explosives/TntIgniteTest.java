package io.github.term4.polyp.vri.explosives;

import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import java.util.concurrent.atomic.AtomicReference;
import net.minestom.server.instance.Instance;
import net.minestom.server.entity.LivingEntity;
import io.github.term4.polyp.presets.vanilla18.Vanilla18;
import io.github.term4.polyp.presets.vanilla.Projectiles;
import io.github.term4.polyp.mechanics.projectile.types.Snowball;
import io.github.term4.polyp.mechanics.projectile.types.ProjectileType;
import io.github.term4.polyp.mechanics.projectile.types.Arrow;
import io.github.term4.polyp.mechanics.projectile.entities.ProjectileEntity;
import io.github.term4.polyp.mechanics.projectile.ProjectileSystem;
import io.github.term4.polyp.mechanics.projectile.ProjectileSnapshot;
import io.github.term4.polyp.mechanics.projectile.ProjectileConfig;
import io.github.term4.polyp.MechanicsKeys;
import io.github.term4.polyp.MechanicsProfile;
import io.github.term4.polyp.api.event.explosion.TntPrimeEvent;
import io.github.term4.polyp.entity.PrimedTnt;
import io.github.term4.polyp.mechanics.explosion.ExplosionSystem;
import io.github.term4.polyp.presets.vanilla18.Explosion;
import io.github.term4.polyp.testsupport.FakePlayer;
import io.github.term4.polyp.testsupport.HeadlessServerTest;
import io.github.term4.polyp.vri.Vri;
import io.github.term4.polyp.vri.VriConfig;
import net.minestom.server.MinecraftServer;
import net.minestom.server.coordinate.BlockVec;
import net.minestom.server.coordinate.Pos;
import net.minestom.server.coordinate.Vec;
import net.minestom.server.entity.PlayerHand;
import net.minestom.server.event.EventDispatcher;
import net.minestom.server.event.EventListener;
import net.minestom.server.event.player.PlayerBlockInteractEvent;
import net.minestom.server.instance.block.Block;
import net.minestom.server.instance.block.BlockFace;
import net.minestom.server.item.ItemStack;
import net.minestom.server.item.Material;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** VRI hand ignition: flint and steel converts the block per the clicker's scope; off-scope clicks and cancelled primes leave it. */
class TntIgniteTest extends HeadlessServerTest {

    @BeforeAll
    static void mechanics() {
        ExplosionSystem.install(polyp, Explosion.config());
        Vri.install(polyp, VriConfig.builder().tntIgnite(true).build());
    }

    private static void click(FakePlayer p, BlockVec pos) {
        EventDispatcher.call(new PlayerBlockInteractEvent(p.player, PlayerHand.MAIN, instance,
                instance.getBlock(pos), pos, new Vec(0.5, 1, 0.5), BlockFace.TOP));
    }

    @Test
    void flintAndSteelIgnitesTheBlock() {
        FakePlayer igniter = FakePlayer.connect(instance, new Pos(20.5, 65, 20.5), "TntIgniter");
        igniter.player.setItemInMainHand(ItemStack.of(Material.FLINT_AND_STEEL));
        BlockVec pos = new BlockVec(22, 65, 20);
        instance.setBlock(pos, Block.TNT);

        click(igniter, pos);

        assertTrue(instance.getBlock(pos).air(), "the block became the entity");
        assertTrue(instance.getEntities().stream().anyMatch(e -> e instanceof PrimedTnt), "primed TNT spawned");
    }

    @Test
    void scopeWithTheToggleOffIgnoresTheClick() {
        FakePlayer bystander = FakePlayer.connect(instance, new Pos(30.5, 65, 20.5), "TntBystander");
        bystander.player.setItemInMainHand(ItemStack.of(Material.FLINT_AND_STEEL));
        polyp.profiles().setPlayer(bystander.player, MechanicsProfile.builder()
                .set(MechanicsKeys.VRI, VriConfig.builder().build()).build());
        BlockVec pos = new BlockVec(32, 65, 20);
        instance.setBlock(pos, Block.TNT);

        click(bystander, pos);

        assertEquals(Block.TNT, instance.getBlock(pos), "off-scope click leaves the block");
        polyp.profiles().setPlayer(bystander.player, null);
    }

    @Test
    void aCancelledPrimeLeavesTheBlock() {
        var veto = EventListener.of(TntPrimeEvent.class, e -> e.setCancelled(true));
        MinecraftServer.getGlobalEventHandler().addListener(veto);
        FakePlayer igniter = FakePlayer.connect(instance, new Pos(40.5, 65, 20.5), "TntVetoed");
        igniter.player.setItemInMainHand(ItemStack.of(Material.FLINT_AND_STEEL));
        BlockVec pos = new BlockVec(42, 65, 20);
        instance.setBlock(pos, Block.TNT);
        try {
            click(igniter, pos);
            assertEquals(Block.TNT, instance.getBlock(pos), "cancelled prime keeps the block");
            assertFalse(instance.getEntities().stream().anyMatch(e -> e instanceof PrimedTnt
                    && e.getPosition().sameBlock(new Pos(42.5, 65, 20.5))), "and spawns nothing");
        } finally {
            MinecraftServer.getGlobalEventHandler().removeListener(veto);
        }
    }

    /** What lit the TNT {@code type} was shot at, or null: it stands. */
    private static TntPrimeEvent lit(Instance world, ProjectileConfig config, ProjectileType type, boolean burning, int x) {
        BlockVec pos = new BlockVec(x, 66, 6);
        world.loadChunk(pos).join();
        world.setBlock(pos, Block.TNT);
        LivingEntity shooter = looseZombie();
        shooter.setInstance(world, new Pos(x + 0.5, 65, 2.5, 0f, 0f)).join();
        AtomicReference<TntPrimeEvent> primed = new AtomicReference<>();
        var listener = EventListener.of(TntPrimeEvent.class, primed::set);
        MinecraftServer.getGlobalEventHandler().addListener(listener);
        try {
            ProjectileEntity shot = new ProjectileSystem(polyp, config)
                    .launch(ProjectileSnapshot.of(shooter, type).withConfig(config).withItem(ItemStack.of(Material.BOW)));
            awaitSpawn(shot);
            if (burning) shot.getEntityMeta().setOnFire(true);
            for (int t = 1; t <= 20 && !shot.isRemoved() && !shot.isStuck(); t++) shot.tick(t * 50L);
            assertTrue(shot.impactCell() != null && shot.impactCell().sameBlock(pos), "hit the TNT");
            shot.remove();
        } finally {
            MinecraftServer.getGlobalEventHandler().removeListener(listener);
            shooter.remove();
        }
        TntPrimeEvent event = primed.get();
        assertEquals(event == null, world.getBlock(pos).compare(Block.TNT));
        if (event != null) {
            assertEquals(TntPrimeEvent.Cause.PROJECTILE, event.cause());
            assertEquals(shooter, event.igniter());
        }
        return event;
    }

    @Test
    void burningArrowLights() {
        assertNotNull(lit(instance, Vanilla18.projectiles(), Arrow.INSTANCE, true, 50));
        assertNotNull(lit(instance, Projectiles.config(), Arrow.INSTANCE, true, 52));
        assertNull(lit(instance, Vanilla18.projectiles(), Arrow.INSTANCE, false, 54));
    }

    @Test
    void onlyModernSnowballLights() {
        assertNull(lit(instance, Vanilla18.projectiles(), Snowball.INSTANCE, true, 56));
        assertNotNull(lit(instance, Projectiles.config(), Snowball.INSTANCE, true, 58));
    }

    @Test
    void modeTurnsItOff() {
        Instance off = flatInstance(MechanicsProfile.builder()
                .set(MechanicsKeys.VRI, VriConfig.builder().tntIgnite(false).build()).build());
        assertNull(lit(off, Projectiles.config(), Arrow.INSTANCE, true, 4));
    }
}
