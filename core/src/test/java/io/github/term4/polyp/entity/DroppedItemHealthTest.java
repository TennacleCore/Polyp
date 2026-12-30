package io.github.term4.polyp.entity;

import java.util.concurrent.atomic.AtomicInteger;
import net.minestom.server.event.EventListener;
import io.github.term4.polyp.api.event.item.ItemDespawnEvent;
import io.github.term4.polyp.MechanicsKeys;
import io.github.term4.polyp.MechanicsProfile;
import io.github.term4.polyp.api.event.damage.DamageEvent;
import io.github.term4.polyp.mechanics.damage.DamageSnapshot;
import io.github.term4.polyp.mechanics.damage.DamageSystem;
import io.github.term4.polyp.mechanics.damage.types.DamageType;
import io.github.term4.polyp.mechanics.damage.types.burning.Ignite;
import io.github.term4.polyp.mechanics.damage.types.burning.LavaDamage;
import io.github.term4.polyp.mechanics.damage.types.explosion.ExplosionDamage;
import io.github.term4.polyp.presets.mmc18.Explosion;
import io.github.term4.polyp.presets.vanilla18.Items;
import io.github.term4.polyp.mechanics.explosion.ExplosionSystem;
import io.github.term4.polyp.testsupport.HeadlessServerTest;
import net.minestom.server.MinecraftServer;
import net.minestom.server.coordinate.Pos;
import net.minestom.server.entity.Entity;
import net.minestom.server.entity.EntityType;
import net.minestom.server.event.Event;
import net.minestom.server.event.EventNode;
import net.minestom.server.instance.Instance;
import net.minestom.server.instance.block.Block;
import net.minestom.server.item.ItemStack;
import net.minestom.server.item.Material;
import org.jetbrains.annotations.NotNull;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DroppedItemHealthTest extends HeadlessServerTest {

    @BeforeAll
    static void installExplosions() {
        ExplosionSystem.install(polyp);
    }

    private static ExplosionSystem explosions() {
        return polyp.module(ExplosionSystem.class);
    }

    private static DroppedItemEntity drop(Instance inst, Material material, Pos at) {
        DroppedItemEntity item = new DroppedItemEntity(ItemStack.of(material), null);
        item.setInstance(inst, at).join();
        return item;
    }

    private static Instance vanillaInstance() {
        return flatInstance(MechanicsProfile.builder().set(MechanicsKeys.ITEM_DAMAGE, Items.damage()).build());
    }

    /** True once the hit destroyed it. */
    private static boolean hurt(DroppedItemEntity item, DamageType type, float amount) {
        services.damage().apply(DamageSnapshot.of(item, type).withAmount(amount));
        return item.isRemoved();
    }

    private static void ticks(Instance inst, int n) {
        for (int i = 0; i < n; i++) inst.tick(System.currentTimeMillis());
    }

    @Test
    void cancelledDespawnStartsOver() {
        Instance inst = flatInstance(MechanicsProfile.builder()
                .set(MechanicsKeys.ITEM_DAMAGE, Items.damage().toBuilder().despawnTicks(5).build()).build());
        DroppedItemEntity item = drop(inst, Material.DIAMOND, new Pos(8.5, 66, 8.5));
        AtomicInteger asked = new AtomicInteger();
        var once = EventListener.of(ItemDespawnEvent.class, e -> {
            if (e.item() == item) e.setCancelled(asked.incrementAndGet() == 1);
        });
        MinecraftServer.getGlobalEventHandler().addListener(once);
        try {
            for (int i = 1; i <= 9; i++) item.tick(i * 50L);
            assertEquals(1, asked.get());
            assertFalse(item.isRemoved());
            item.tick(500L);
            assertTrue(item.isRemoved());
        } finally {
            MinecraftServer.getGlobalEventHandler().removeListener(once);
        }
    }

    @Test
    void oneVanillaBlastClears() {
        DroppedItemEntity item = drop(vanillaInstance(), Material.DIAMOND, new Pos(20.5, 66, 20.5));
        assertTrue(hurt(item, ExplosionDamage.INSTANCE, 27f));
    }

    // ItemEntity.hurtServer: (int) (health - amount)
    @Test
    void healthTruncates() {
        DroppedItemEntity item = drop(vanillaInstance(), Material.DIAMOND, new Pos(22.5, 66, 22.5));
        assertFalse(hurt(item, ExplosionDamage.INSTANCE, 2.5f));
        assertEquals(2, item.health());
    }

    /** The captured MineMen counts: fireball 2 -> 3 blasts, TNT 3 -> 2. */
    @Test
    void pricedBlastsStack() {
        Instance inst = vanillaInstance();
        DroppedItemEntity item = drop(inst, Material.DIAMOND, new Pos(24.5, 66, 24.5));
        assertFalse(hurt(item, ExplosionDamage.INSTANCE, 2f));
        assertFalse(hurt(item, ExplosionDamage.INSTANCE, 2f));
        assertTrue(hurt(item, ExplosionDamage.INSTANCE, 2f));

        DroppedItemEntity tnt = drop(inst, Material.DIAMOND, new Pos(26.5, 66, 26.5));
        assertFalse(hurt(tnt, ExplosionDamage.INSTANCE, 3f));
        assertTrue(hurt(tnt, ExplosionDamage.INSTANCE, 3f));
    }

    @Test
    void netherStarResistsBlasts() {
        DroppedItemEntity star = drop(vanillaInstance(), Material.NETHER_STAR, new Pos(28.5, 66, 28.5));
        assertFalse(hurt(star, ExplosionDamage.INSTANCE, 99f));
        assertTrue(hurt(star, LavaDamage.INSTANCE, 99f), "lava still takes it");
    }

    @Test
    void overridesBothWays() {
        Instance inst = flatInstance(MechanicsProfile.builder()
                .set(MechanicsKeys.ITEM_DAMAGE, ItemEntityHealthConfig.builder()
                        .health(5)
                        .health(Material.DIAMOND, 12)
                        .vulnerable(Material.NETHER_STAR, ExplosionDamage.KEY)
                        .immune(Material.STICK, LavaDamage.KEY)
                        .build()).build());

        DroppedItemEntity tough = drop(inst, Material.DIAMOND, new Pos(34.5, 66, 34.5));
        assertEquals(12, tough.maxHealth());
        assertFalse(hurt(tough, ExplosionDamage.INSTANCE, 11f));
        tough.setHealth(2);
        assertTrue(hurt(tough, ExplosionDamage.INSTANCE, 2f));

        assertTrue(hurt(drop(inst, Material.NETHER_STAR, new Pos(36.5, 66, 36.5)), ExplosionDamage.INSTANCE, 99f));
        assertFalse(hurt(drop(inst, Material.STICK, new Pos(38.5, 66, 38.5)), LavaDamage.INSTANCE, 99f));
    }

    @Test
    void damageEventCancels() {
        DroppedItemEntity item = drop(vanillaInstance(), Material.DIAMOND, new Pos(40.5, 66, 40.5));
        EventNode<@NotNull Event> node = EventNode.all("test:item-cancel");
        node.addListener(DamageEvent.class, e -> {
            if (e.target() == item) e.setCancelled(true);
        });
        MinecraftServer.getGlobalEventHandler().addChild(node);
        try {
            assertEquals(DamageSystem.DamageOutcome.IMMUNE,
                    services.damage().apply(DamageSnapshot.of(item, ExplosionDamage.INSTANCE).withAmount(99f)));
            assertFalse(item.isRemoved());
        } finally {
            MinecraftServer.getGlobalEventHandler().removeChild(node);
        }
    }

    // the flame relights it every tick (1.8 ++fireTicks, 26 igniteForSeconds), so on_fire charges beside in_fire
    @Test
    void flameTakesThreeTicks() {
        Instance inst = vanillaInstance();
        inst.setBlock(3, 64, 3, Block.FIRE);
        DroppedItemEntity item = drop(inst, Material.DIAMOND, new Pos(3.5, 64, 3.5));
        ticks(inst, 2);
        assertFalse(item.isRemoved());
        assertTrue(item.getEntityMeta().isOnFire());
        ticks(inst, 1);
        assertTrue(item.isRemoved());
    }

    @Test
    void lavaTakesOneTick() {
        Instance inst = vanillaInstance();
        inst.setBlock(5, 64, 5, Block.LAVA);
        DroppedItemEntity item = drop(inst, Material.DIAMOND, new Pos(5.5, 64, 5.5));
        ticks(inst, 1);
        assertTrue(item.isRemoved());
    }

    @Test
    void cactusTakesFiveTicks() {
        Instance inst = vanillaInstance();
        inst.setBlock(7, 64, 7, Block.CACTUS);
        DroppedItemEntity item = drop(inst, Material.DIAMOND, new Pos(7.5, 64, 7.5));
        ticks(inst, 4);
        assertFalse(item.isRemoved());
        ticks(inst, 1);
        assertTrue(item.isRemoved());
    }

    // 26.1 ItemEntity.fireImmune: damage_resistant #is_fire
    @Test
    void netheriteIgnoresLava() {
        Instance inst = vanillaInstance();
        inst.setBlock(9, 64, 9, Block.LAVA);
        DroppedItemEntity item = drop(inst, Material.NETHERITE_INGOT, new Pos(9.5, 64, 9.5));
        ticks(inst, 5);
        assertFalse(item.isRemoved());
        assertFalse(item.getEntityMeta().isOnFire());
    }

    @Test
    void burnOutlivesFlame() {
        Instance inst = vanillaInstance();
        inst.setBlock(11, 64, 11, Block.FIRE);
        DroppedItemEntity item = drop(inst, Material.DIAMOND, new Pos(11.5, 64, 11.5));
        ticks(inst, 1);
        inst.setBlock(11, 64, 11, Block.AIR);
        ticks(inst, 30);
        assertFalse(item.isRemoved());
        ticks(inst, 50);
        assertTrue(item.isRemoved());
    }

    @Test
    void waterDouses() {
        Instance inst = vanillaInstance();
        DroppedItemEntity item = drop(inst, Material.DIAMOND, new Pos(13.5, 64, 13.5));
        Ignite.ignite(item, 160, DamageSystem.KEY);
        assertTrue(item.getEntityMeta().isOnFire());
        inst.setBlock(13, 64, 13, Block.WATER);
        ticks(inst, 1);
        assertEquals(0, Ignite.fireTicks(item));
        assertFalse(item.getEntityMeta().isOnFire());
    }

    @Test
    void blastClearsLoot() {
        Instance inst = flatInstance(MechanicsProfile.builder()
                .set(MechanicsKeys.ITEM_DAMAGE, Items.damage())
                .set(MechanicsKeys.EXPLOSION, Explosion.config())
                .build());
        DroppedItemEntity item = drop(inst, Material.DIAMOND, new Pos(50.5, 66, 50.5));
        // the explosion config resolves off the source's scope chain
        Entity source = new Entity(EntityType.TNT);
        source.setInstance(inst, new Pos(50.5, 66, 54.5)).join();
        try {
            explosions().explode(inst, new Pos(50.5, 66, 50.5), 4.0f, source);
            assertFalse(item.isRemoved(), "TNT prices 3 against health 5");
            explosions().explode(inst, new Pos(50.5, 66, 50.5), 4.0f, source);
            assertTrue(item.isRemoved());
        } finally {
            if (!item.isRemoved()) item.remove();
            source.remove();
        }
    }

    /** MineMen's Emerald Rush clears a stack in one blast: a scoped itemDamage over the duel preset. */
    @Test
    void scopedPriceClears() {
        MechanicsProfile duels = MechanicsProfile.builder()
                .set(MechanicsKeys.ITEM_DAMAGE, Items.damage())
                .set(MechanicsKeys.EXPLOSION, Explosion.config())
                .build();
        MechanicsProfile rush = MechanicsProfile.builder()
                .set(MechanicsKeys.ITEM_DAMAGE, Items.damage())
                .set(MechanicsKeys.EXPLOSION, Explosion.config().toBuilder().itemDamage(ctx -> 5.0).build())
                .build();
        Instance duelWorld = flatInstance(duels);
        Instance rushWorld = flatInstance(rush);
        DroppedItemEntity duelLoot = drop(duelWorld, Material.DIAMOND, new Pos(60.5, 66, 60.5));
        DroppedItemEntity rushLoot = drop(rushWorld, Material.DIAMOND, new Pos(60.5, 66, 60.5));
        Entity duelTnt = new Entity(EntityType.TNT);
        Entity rushTnt = new Entity(EntityType.TNT);
        duelTnt.setInstance(duelWorld, new Pos(60.5, 66, 64.5)).join();
        rushTnt.setInstance(rushWorld, new Pos(60.5, 66, 64.5)).join();
        try {
            explosions().explode(duelWorld, new Pos(60.5, 66, 60.5), 4.0f, duelTnt);
            explosions().explode(rushWorld, new Pos(60.5, 66, 60.5), 4.0f, rushTnt);
            assertFalse(duelLoot.isRemoved());
            assertTrue(rushLoot.isRemoved());
        } finally {
            if (!duelLoot.isRemoved()) duelLoot.remove();
            if (!rushLoot.isRemoved()) rushLoot.remove();
            duelTnt.remove();
            rushTnt.remove();
        }
    }

    /** No price: the raw curve, far above 5 at the center and under it at the rim. */
    @Test
    void curvePricesByDistance() {
        Instance inst = flatInstance(MechanicsProfile.builder()
                .set(MechanicsKeys.ITEM_DAMAGE, Items.damage())
                .set(MechanicsKeys.EXPLOSION, io.github.term4.polyp.presets.vanilla18.Explosion.config())
                .build());
        Pos center = new Pos(70.5, 66, 70.5);
        DroppedItemEntity near = drop(inst, Material.DIAMOND, center);
        DroppedItemEntity far = drop(inst, Material.DIAMOND, new Pos(70.5, 66, 78.0));
        Entity source = new Entity(EntityType.TNT);
        source.setInstance(inst, new Pos(70.5, 66, 66.5)).join();
        try {
            explosions().explode(inst, center, 4.0f, source);
            assertTrue(near.isRemoved());
            assertFalse(far.isRemoved());
        } finally {
            if (!near.isRemoved()) near.remove();
            if (!far.isRemoved()) far.remove();
            source.remove();
        }
    }

    /** A scope must be able to unset a preset's knob: layering a value would keep the duel price underneath. */
    @Test
    void droppedPriceRestoresCurve() {
        Instance inst = flatInstance(MechanicsProfile.builder()
                .set(MechanicsKeys.ITEM_DAMAGE, Items.damage())
                .set(MechanicsKeys.EXPLOSION, Explosion.config().toBuilder().clear("itemDamage").build())
                .build());
        DroppedItemEntity loot = drop(inst, Material.DIAMOND, new Pos(80.5, 66, 80.5));
        Entity source = new Entity(EntityType.TNT);
        source.setInstance(inst, new Pos(80.5, 66, 84.5)).join();
        try {
            explosions().explode(inst, new Pos(80.5, 66, 80.5), 4.0f, source);
            assertTrue(loot.isRemoved());
        } finally {
            if (!loot.isRemoved()) loot.remove();
            source.remove();
        }
    }

    /** A sourceless blast still resolves its world's preset, not the install config. */
    @Test
    void sourcelessUsesWorldPreset() {
        Instance inst = flatInstance(MechanicsProfile.builder()
                .set(MechanicsKeys.ITEM_DAMAGE, Items.damage())
                .set(MechanicsKeys.EXPLOSION, Explosion.config())
                .build());
        DroppedItemEntity item = drop(inst, Material.DIAMOND, new Pos(60.5, 66, 60.5));
        try {
            explosions().explode(inst, new Pos(60.5, 66, 60.5), 4.0f, null);
            assertFalse(item.isRemoved());
            explosions().explode(inst, new Pos(60.5, 66, 60.5), 4.0f, null);
            assertTrue(item.isRemoved());
        } finally {
            if (!item.isRemoved()) item.remove();
        }
    }

    /** Pricing keys off the blast power: a fireball-scale blast costs 2 with no fireball entity. */
    @Test
    void fireballPowerPricesTwo() {
        Instance inst = flatInstance(MechanicsProfile.builder()
                .set(MechanicsKeys.ITEM_DAMAGE, Items.damage())
                .set(MechanicsKeys.EXPLOSION, Explosion.config())
                .build());
        DroppedItemEntity item = drop(inst, Material.DIAMOND, new Pos(64.5, 66, 64.5));
        try {
            explosions().explode(inst, new Pos(64.5, 66, 64.5), 2.0f, null);
            explosions().explode(inst, new Pos(64.5, 66, 64.5), 2.0f, null);
            assertFalse(item.isRemoved());
            explosions().explode(inst, new Pos(64.5, 66, 64.5), 2.0f, null);
            assertTrue(item.isRemoved());
        } finally {
            if (!item.isRemoved()) item.remove();
        }
    }
}
