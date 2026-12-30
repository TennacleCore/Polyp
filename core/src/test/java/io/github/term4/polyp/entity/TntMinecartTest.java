package io.github.term4.polyp.entity;

import io.github.term4.polyp.MechanicsProfile;
import io.github.term4.polyp.api.event.explosion.ExplosionEvent;
import io.github.term4.polyp.api.event.explosion.TntMinecartPrimeEvent;
import io.github.term4.polyp.mechanics.damage.DamageSnapshot;
import io.github.term4.polyp.mechanics.damage.types.explosion.ExplosionDamage;
import io.github.term4.polyp.mechanics.damage.types.melee.MeleeDamage;
import io.github.term4.polyp.mechanics.explosion.ExplosionSystem;
import io.github.term4.polyp.mechanics.projectile.ProjectileConfig;
import io.github.term4.polyp.mechanics.projectile.ProjectileSnapshot;
import io.github.term4.polyp.mechanics.projectile.ProjectileSystem;
import io.github.term4.polyp.mechanics.projectile.entities.ProjectileEntity;
import io.github.term4.polyp.mechanics.projectile.types.Arrow;
import io.github.term4.polyp.presets.vanilla.Projectiles;
import io.github.term4.polyp.presets.vanilla.Vanilla;
import io.github.term4.polyp.presets.vanilla18.Vanilla18;
import io.github.term4.polyp.testsupport.FakePlayer;
import io.github.term4.polyp.testsupport.HeadlessServerTest;
import io.github.term4.polyp.vri.Vri;
import io.github.term4.polyp.world.MechanicsWorld;
import net.minestom.server.MinecraftServer;
import net.minestom.server.coordinate.BlockVec;
import net.minestom.server.coordinate.Pos;
import net.minestom.server.coordinate.Vec;
import net.minestom.server.entity.Entity;
import net.minestom.server.entity.GameMode;
import net.minestom.server.entity.ItemEntity;
import net.minestom.server.entity.LivingEntity;
import net.minestom.server.entity.PlayerHand;
import net.minestom.server.event.Event;
import net.minestom.server.event.EventDispatcher;
import net.minestom.server.event.EventListener;
import net.minestom.server.event.player.PlayerBlockInteractEvent;
import net.minestom.server.instance.Instance;
import net.minestom.server.instance.block.Block;
import net.minestom.server.instance.block.BlockFace;
import net.minestom.server.item.ItemStack;
import net.minestom.server.item.Material;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TntMinecartTest extends HeadlessServerTest {

    @BeforeAll
    static void mechanics() {
        ExplosionSystem.install(polyp);
        Vri.install(polyp);
    }

    private static Block rail(Block block, String shape) { return block.withProperty("shape", shape); }

    private static Instance world(MechanicsProfile profile, Block... eastward) {
        Instance inst = flatInstance(profile);
        for (int i = 0; i < eastward.length; i++) inst.setBlock(2 + i, 64, 8, eastward[i]);
        return inst;
    }

    private static TntMinecart cart(Instance inst, Pos pos) {
        TntMinecart cart = new TntMinecart();
        cart.setInstance(inst, pos).join();
        return cart;
    }

    private static TntMinecart onRail(Instance inst, int x) {
        TntMinecart cart = TntMinecart.place(MechanicsWorld.of(inst), new BlockVec(x, 64, 8), null, null);
        awaitSpawn(cart);
        return cart;
    }

    private static void push(TntMinecart cart, double x) { cart.setVelocity(new Vec(x * 20, 0, 0)); }

    private static void tick(TntMinecart cart, int ticks) {
        for (int i = 0; i < ticks && !cart.isRemoved(); i++) cart.tick(i * 50L);
    }

    private static <E extends Event> List<E> heard(Class<E> type, Runnable body) {
        List<E> out = new ArrayList<>();
        EventListener<E> listener = EventListener.of(type, out::add);
        MinecraftServer.getGlobalEventHandler().addListener(listener);
        try {
            body.run();
        } finally {
            MinecraftServer.getGlobalEventHandler().removeListener(listener);
        }
        return out;
    }

    private static void hit(TntMinecart cart, Entity source, float amount) {
        cart.hurt(DamageSnapshot.of(cart, MeleeDamage.INSTANCE).withSource(source).withAmount(amount), services);
    }

    private static void blast(TntMinecart cart) {
        cart.hurt(DamageSnapshot.of(cart, ExplosionDamage.INSTANCE).withAmount(1f), services);
    }

    private static Set<Material> drops(Instance inst) {
        long until = System.currentTimeMillis() + 1000;
        Set<Material> out = Set.of();
        while (out.isEmpty() && System.currentTimeMillis() < until) {
            out = inst.getEntities().stream().filter(e -> e instanceof ItemEntity)
                    .map(e -> ((ItemEntity) e).getItemStack().material()).collect(Collectors.toSet());
        }
        return out;
    }

    @Test
    void placesOnRailsOnly() {
        Instance inst = world(Vanilla18.profile(), rail(Block.RAIL, "east_west"));
        FakePlayer p = FakePlayer.connect(inst, new Pos(2.5, 64, 4.5), "CartPlacer");
        p.player.setItemInMainHand(ItemStack.of(Material.TNT_MINECART));
        for (BlockVec at : List.of(new BlockVec(5, 63, 5), new BlockVec(2, 64, 8))) {
            EventDispatcher.call(new PlayerBlockInteractEvent(p.player, PlayerHand.MAIN, inst, inst.getBlock(at), at,
                    new Vec(0.5, 0, 0.5), BlockFace.TOP));
        }
        assertTrue(p.player.getItemInMainHand().isAir());
        List<TntMinecart> carts = new ArrayList<>();
        long until = System.currentTimeMillis() + 1000;
        while (carts.isEmpty() && System.currentTimeMillis() < until) {
            inst.getEntities().forEach(e -> { if (e instanceof TntMinecart c) carts.add(c); });
        }
        assertEquals(1, carts.size());
        assertEquals(new Pos(2.5, 64.0625, 8.5), carts.getFirst().getPosition());
        assertEquals(TntMinecart.LEGACY, carts.getFirst().rules());
    }

    @Test
    void rollsAndSlows() {
        Block flat = rail(Block.RAIL, "east_west");
        TntMinecart cart = onRail(world(Vanilla18.profile(), flat, flat, flat), 2);
        push(cart, 0.4);
        tick(cart, 1);
        assertEquals(2.9, cart.getPosition().x(), 1e-6);
        assertEquals(64.0625, cart.getPosition().y(), 1e-9);
        assertEquals(0.4 * 0.96, cart.getVelocity().x() / 20, 1e-6);
    }

    @Test
    void goldenRails() {
        Block golden = rail(Block.POWERED_RAIL, "east_west");
        TntMinecart boosted = onRail(world(Vanilla.profile(), golden.withProperty("powered", "true")), 2);
        push(boosted, 0.2);
        tick(boosted, 1);
        assertEquals(0.2 * 0.96 + 0.06, boosted.getVelocity().x() / 20, 1e-6);

        TntMinecart braked = onRail(world(Vanilla.profile(), golden), 2);
        push(braked, 0.2);
        tick(braked, 1);
        assertEquals(0.1 * 0.96, braked.getVelocity().x() / 20, 1e-6);
    }

    @Test
    void rollsDownhill() {
        TntMinecart cart = onRail(world(Vanilla18.profile(), rail(Block.RAIL, "ascending_east")), 2);
        assertEquals(64.5625, cart.getPosition().y(), 1e-9);
        tick(cart, 1);
        assertEquals(-(0.0078125 * 0.96 + 0.0078125 * 0.05), cart.getVelocity().x() / 20, 1e-6);
        assertEquals(64.5625 - 0.0078125, cart.getPosition().y(), 1e-6);
    }

    @Test
    void climbsAndTurns() {
        Block flat = rail(Block.RAIL, "east_west");
        Instance inst = world(Vanilla18.profile(), flat, rail(Block.RAIL, "ascending_east"));
        inst.setBlock(4, 65, 8, flat);
        inst.setBlock(5, 65, 8, rail(Block.RAIL, "south_west"));
        inst.setBlock(5, 65, 9, rail(Block.RAIL, "north_south"));
        inst.setBlock(5, 65, 10, rail(Block.RAIL, "north_south"));
        TntMinecart cart = onRail(inst, 2);
        push(cart, 0.8);
        for (int i = 0; i < 40 && cart.getPosition().blockZ() == 8; i++) tick(cart, 1);
        tick(cart, 1); // the curve overshoots, the next rail pulls it onto its line
        assertEquals(5.5, cart.getPosition().x(), 1e-6);
        assertEquals(65.0625, cart.getPosition().y(), 1e-6);
        assertEquals(9, cart.getPosition().blockZ());
    }

    @Test
    void activatorRailLights() {
        TntMinecart cart = onRail(world(Vanilla18.profile(), rail(Block.ACTIVATOR_RAIL, "east_west").withProperty("powered", "true")), 2);
        List<ExplosionEvent> blasts = heard(ExplosionEvent.class, () -> {
            tick(cart, 1);
            assertEquals(79, cart.fuse());
            tick(cart, 79);
            assertFalse(cart.isRemoved());
            tick(cart, 1);
        });
        assertTrue(cart.isRemoved());
        assertEquals(4f, blasts.getFirst().power(), 1e-6);
    }

    @Test
    void primeCanBeRefused() {
        TntMinecart cart = cart(flatInstance(Vanilla.profile()), new Pos(8.5, 64, 8.5));
        EventListener<TntMinecartPrimeEvent> veto = EventListener.of(TntMinecartPrimeEvent.class, e -> e.setCancelled(true));
        MinecraftServer.getGlobalEventHandler().addListener(veto);
        try {
            assertFalse(cart.prime(null));
        } finally {
            MinecraftServer.getGlobalEventHandler().removeListener(veto);
        }
        assertFalse(cart.primed());
        assertTrue(cart.prime(null));
    }

    @Test
    void litSparesRails() {
        Instance inst = world(Vanilla18.profile(), rail(Block.RAIL, "east_west"));
        inst.setBlock(2, 64, 10, Block.DIRT);
        MechanicsWorld world = MechanicsWorld.of(inst);
        TntMinecart cart = onRail(inst, 2);
        assertFalse(cart.spares(world, new BlockVec(2, 64, 8), inst.getBlock(2, 64, 8)));
        cart.prime(null);
        List<ExplosionEvent> blasts = heard(ExplosionEvent.class, () -> tick(cart, 81));
        assertTrue(blasts.getFirst().blocks().stream().anyMatch(b -> b.sameBlock(new Vec(2, 64, 10))));
        assertFalse(blasts.getFirst().blocks().stream().anyMatch(b -> b.sameBlock(new Vec(2, 64, 8)) || b.sameBlock(new Vec(2, 63, 8))));
    }

    @Test
    void breaksByEra() {
        FakePlayer p = FakePlayer.connect(instance, new Pos(0.5, 64, 0.5), "CartBreaker");
        Instance old = flatInstance(Vanilla18.profile());
        TntMinecart legacy = cart(old, new Pos(8.5, 64, 8.5));
        hit(legacy, p.player, 4f);
        assertFalse(legacy.isRemoved(), "40 is not over 40");
        hit(legacy, p.player, 1f);
        assertTrue(legacy.isRemoved());
        assertEquals(Set.of(Material.MINECART, Material.TNT), drops(old));

        Instance now = flatInstance(Vanilla.profile());
        TntMinecart modern = cart(now, new Pos(8.5, 64, 8.5));
        hit(modern, p.player, 5f);
        assertTrue(modern.isRemoved());
        assertEquals(Set.of(Material.TNT_MINECART), drops(now));

        p.player.setGameMode(GameMode.CREATIVE);
        TntMinecart creative = cart(now, new Pos(4.5, 64, 4.5));
        assertTrue(heard(ExplosionEvent.class, () -> hit(creative, p.player, 1f)).isEmpty());
        assertTrue(creative.isRemoved());
    }

    @Test
    void blastChainsByEra() {
        TntMinecart legacy = cart(flatInstance(Vanilla18.profile()), new Pos(8.5, 64, 8.5));
        blast(legacy);
        assertFalse(legacy.isRemoved(), "1.8 needs the damage too");
        TntMinecart broken = cart(flatInstance(Vanilla18.profile()), new Pos(8.5, 64, 8.5));
        assertEquals(1, heard(ExplosionEvent.class, () -> broken.hurt(
                DamageSnapshot.of(broken, ExplosionDamage.INSTANCE).withAmount(10f), services)).size());

        TntMinecart modern = cart(flatInstance(Vanilla.profile()), new Pos(8.5, 64, 8.5));
        blast(modern);
        assertFalse(modern.isRemoved());
        assertTrue(modern.primed() && modern.fuse() <= 38);
    }

    @Test
    void longFallExplodes() {
        for (MechanicsProfile era : List.of(Vanilla18.profile(), Vanilla.profile())) {
            TntMinecart low = cart(flatInstance(era), new Pos(8.5, 66.5, 8.5));
            assertTrue(heard(ExplosionEvent.class, () -> tick(low, 60)).isEmpty());
            TntMinecart high = cart(flatInstance(era), new Pos(8.5, 70, 8.5));
            assertEquals(1, heard(ExplosionEvent.class, () -> tick(high, 60)).size());
        }
    }

    @Test
    void sprintHitPushes() {
        Instance inst = flatInstance(Vanilla18.profile());
        FakePlayer p = FakePlayer.connect(inst, new Pos(6.5, 64, 8.5, -90, 0), "CartPusher");
        TntMinecart cart = cart(inst, new Pos(8.5, 64, 8.5));
        var kb = new io.github.term4.polyp.mechanics.knockback.KnockbackCalculator(services);
        var config = Vanilla18.profile().get(io.github.term4.polyp.MechanicsKeys.KNOCKBACK);
        assertNull(kb.compute(new io.github.term4.polyp.mechanics.knockback.KnockbackSnapshot(
                cart, true, p.player, null, null, config, 0)));
        Vec pushed = kb.compute(new io.github.term4.polyp.mechanics.knockback.KnockbackSnapshot(
                cart, true, p.player, null, null, config, 1));
        assertEquals(0.5 * 20, pushed.x(), 1e-4);
        assertEquals(0.1 * 20, pushed.y(), 1e-4);
    }

    private static List<ExplosionEvent> shoot(MechanicsProfile era, ProjectileConfig config, boolean burning) {
        Instance inst = flatInstance(era);
        TntMinecart cart = cart(inst, new Pos(8.5, 64, 8.5));
        LivingEntity shooter = looseZombie();
        shooter.setInstance(inst, new Pos(8.5, 63, 4.5, 0f, 0f)).join();
        return heard(ExplosionEvent.class, () -> {
            ProjectileEntity shot = new ProjectileSystem(polyp, config)
                    .launch(ProjectileSnapshot.of(shooter, Arrow.INSTANCE).withConfig(config).withItem(ItemStack.of(Material.BOW)));
            awaitSpawn(shot);
            if (burning) shot.getEntityMeta().setOnFire(true);
            for (int t = 1; t <= 20 && !shot.isRemoved() && !shot.isStuck(); t++) shot.tick(t * 50L);
            assertTrue(cart.isRemoved()); // an unlit arrow breaks it, over 4 damage
            if (burning) assertEquals(shooter, cart.igniter());
        });
    }

    @Test
    void burningArrowSetsOff() {
        assertEquals(1, shoot(Vanilla18.profile(), Vanilla18.projectiles(), true).size());
        assertEquals(1, shoot(Vanilla.profile(), Projectiles.config(), true).size());
        assertEquals(0, shoot(Vanilla18.profile(), Vanilla18.projectiles(), false).size());
    }

    @Test
    void bodiesPush() {
        Block flat = rail(Block.RAIL, "east_west");
        Instance inst = world(Vanilla18.profile(), flat, flat, flat);
        TntMinecart cart = onRail(inst, 3);
        FakePlayer.connect(inst, new Pos(2.8, 64, 8.5), "CartShover");
        tick(cart, 1);
        assertEquals(0.05 * 0.96, cart.getVelocity().x() / 20, 1e-6);
    }
}
