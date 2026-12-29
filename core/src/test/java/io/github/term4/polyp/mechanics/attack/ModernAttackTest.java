package io.github.term4.polyp.mechanics.attack;

import io.github.term4.polyp.api.event.attack.MaceSmashEvent;
import io.github.term4.polyp.api.event.attack.RiptideEvent;
import io.github.term4.polyp.MechanicsKeys;
import io.github.term4.polyp.api.event.attack.AttackEvent;
import io.github.term4.polyp.mechanics.explosion.ExplosionSystem;
import io.github.term4.polyp.presets.vanilla.Attack;
import io.github.term4.polyp.presets.vanilla.Vanilla;
import io.github.term4.polyp.testsupport.FakePlayer;
import io.github.term4.polyp.testsupport.HeadlessServerTest;
import io.github.term4.polyp.tracking.AttackStrengthTracker;
import net.minestom.server.MinecraftServer;
import net.minestom.server.ServerFlag;
import net.minestom.server.component.DataComponents;
import net.minestom.server.coordinate.Pos;
import net.minestom.server.entity.EntityType;
import net.minestom.server.entity.LivingEntity;
import net.minestom.server.entity.PlayerHand;
import net.minestom.server.entity.attribute.Attribute;
import net.minestom.server.event.Event;
import net.minestom.server.event.EventDispatcher;
import net.minestom.server.event.EventNode;
import net.minestom.server.event.item.PlayerCancelItemUseEvent;
import net.minestom.server.event.player.PlayerStabEvent;
import net.minestom.server.event.player.PlayerUseItemEvent;
import net.minestom.server.instance.Instance;
import net.minestom.server.instance.Weather;
import net.minestom.server.instance.block.Block;
import net.minestom.server.item.ItemStack;
import net.minestom.server.item.Material;
import net.minestom.server.item.component.EnchantmentList;
import net.minestom.server.item.enchant.Enchantment;
import net.minestom.server.network.packet.client.play.ClientPlayerPositionPacket;
import net.minestom.server.network.packet.server.play.EntityImpulsePacket;
import net.minestom.server.network.packet.server.play.ExplosionPacket;
import net.minestom.server.network.packet.server.play.ParticlePacket;
import net.minestom.server.particle.Particle;
import net.minestom.server.network.packet.client.play.ClientTeleportConfirmPacket;
import io.github.term4.polyp.api.event.damage.DamageAppliedEvent;
import net.minestom.server.entity.damage.DamageType;
import net.minestom.server.registry.RegistryKey;
import net.minestom.server.network.packet.server.play.EntityVelocityPacket;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import io.github.term4.polyp.mechanics.damage.types.fall.FallDamage;
import net.minestom.server.coordinate.Vec;
import net.minestom.server.world.biome.Biome;

import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** 26.x {@code Player.attack} under the vanilla preset: the charge read before the hit's reset, and the crit it gates. */
class ModernAttackTest extends HeadlessServerTest {

    private static final AtomicReference<AttackEvent> SEEN = new AtomicReference<>();
    private static final AtomicInteger IDS = new AtomicInteger();

    @BeforeAll
    static void installAttack() {
        AttackSystem.install(polyp);
        ExplosionSystem.install(polyp);
        MinecraftServer.getGlobalEventHandler().addListener(AttackEvent.class, e -> {
            e.critical();
            SEEN.set(e);
        });
    }

    private static AttackEvent falling(Consumer<FakePlayer> before) {
        Instance inst = flatInstance(Vanilla.profile());
        int id = IDS.incrementAndGet();
        FakePlayer attacker = FakePlayer.connect(inst, new Pos(8.5, 65, 8.5, 0f, 0f), "Ma" + id);
        FakePlayer victim = FakePlayer.connect(inst, new Pos(8.5, 64, 10.5), "Mv" + id);
        try {
            attacker.player.addPacketToQueue(new ClientTeleportConfirmPacket(attacker.player.getLastSentTeleportId(), attacker.player.getPosition()));
            attacker.player.addPacketToQueue(new ClientPlayerPositionPacket(new Pos(8.5, 66, 8.5), (byte) 0));
            attacker.player.addPacketToQueue(new ClientPlayerPositionPacket(new Pos(8.5, 65.8, 8.5), (byte) 0));
            attacker.player.interpretPacketQueue();
            before.accept(attacker);
            SEEN.set(null);
            polyp.module(AttackSystem.class).apply(new AttackSnapshot(attacker.player, victim.player, null));
            return SEEN.get();
        } finally {
            attacker.player.remove();
            victim.player.remove();
        }
    }

    @Test
    void fullChargeFallingCrits() {
        AttackEvent hit = falling(a -> {});
        assertEquals(1f, hit.strength());
        assertTrue(hit.critical());
    }

    @Test
    void sprintingNeverCrits() {
        assertFalse(falling(a -> a.player.setSprinting(true)).critical());
    }

    @Test
    void weakChargeNeverCrits() {
        // a fist's delay is 5 ticks: half a tick in
        AttackEvent hit = falling(a -> AttackStrengthTracker.reset(a.player));
        assertEquals(0.1f, hit.strength(), 1e-6);
        assertFalse(hit.critical());
    }

    @Test
    void swordSweepsTheBystander() {
        Instance inst = flatInstance(Vanilla.profile());
        FakePlayer attacker = FakePlayer.connect(inst, new Pos(8.5, 64, 8.5, 0f, 0f), "MaSweep");
        LivingEntity target = new LivingEntity(EntityType.ZOMBIE);
        LivingEntity bystander = new LivingEntity(EntityType.ZOMBIE);
        LivingEntity far = new LivingEntity(EntityType.ZOMBIE);
        target.setInstance(inst, new Pos(8.5, 64, 10.5)).join();
        bystander.setInstance(inst, new Pos(9.5, 64, 10.5)).join();
        far.setInstance(inst, new Pos(12.5, 64, 10.5)).join();
        for (LivingEntity e : new LivingEntity[]{target, bystander, far}) e.setHealth(20f);
        try {
            attacker.player.refreshOnGround(true);
            attacker.player.setItemInMainHand(ItemStack.of(Material.IRON_SWORD));
            polyp.module(AttackSystem.class).apply(new AttackSnapshot(attacker.player, target, null));
            assertTrue(target.getHealth() < 20f);
            // 1 + 0 x base, less a zombie's 2 armor (6%)
            assertEquals(20f - 0.94f, bystander.getHealth(), 1e-4);
            assertEquals(20f, far.getHealth());
            assertTrue(attacker.sent(ParticlePacket.class).stream()
                    .anyMatch(p -> p.particle() == Particle.DAMAGE_INDICATOR && p.particleCount() == 2));
        } finally {
            attacker.player.remove();
            target.remove();
            bystander.remove();
            far.remove();
        }
    }

    @Test
    void attackKnockbackAttributePushes() {
        double plain = pushFrom(0.0, "MaKb0"), extra = pushFrom(1.0, "MaKb1");
        // LivingEntity.knockback halves the motion before the extra 0.5
        assertEquals(plain / 2 + 0.5, extra, 1e-6);
    }

    private double pushFrom(double attackKnockback, String name) {
        Instance inst = flatInstance(Vanilla.profile());
        FakePlayer attacker = FakePlayer.connect(inst, new Pos(8.5, 64, 8.5, 0f, 0f), name);
        LivingEntity target = new LivingEntity(EntityType.ZOMBIE);
        target.setInstance(inst, new Pos(8.5, 64, 10.5)).join();
        try {
            attacker.player.getAttribute(Attribute.ATTACK_KNOCKBACK).setBaseValue(attackKnockback);
            polyp.module(AttackSystem.class).apply(new AttackSnapshot(attacker.player, target, null));
            var v = target.getVelocity();
            return Math.hypot(v.x(), v.z()) / ServerFlag.SERVER_TICKS_PER_SECOND;
        } finally {
            attacker.player.remove();
            target.remove();
        }
    }

    @Test
    void theHitResetsTheCharge() {
        Instance inst = flatInstance(Vanilla.profile());
        FakePlayer attacker = FakePlayer.connect(inst, new Pos(8.5, 64, 8.5, 0f, 0f), "MaReset");
        FakePlayer victim = FakePlayer.connect(inst, new Pos(8.5, 64, 10.5), "MvReset");
        try {
            polyp.module(AttackSystem.class).apply(new AttackSnapshot(attacker.player, victim.player, null));
            assertEquals(0.1f, AttackStrengthTracker.strength(attacker.player, services.attributes()), 1e-6);
        } finally {
            attacker.player.remove();
            victim.player.remove();
        }
    }
    @Test
    void maceSmashesByTheFall() {
        Instance inst = flatInstance(Vanilla.profile());
        FakePlayer attacker = FakePlayer.connect(inst, new Pos(8.5, 65, 8.5, 0f, 0f), "MaMace");
        LivingEntity target = new LivingEntity(EntityType.ZOMBIE);
        LivingEntity bystander = new LivingEntity(EntityType.ZOMBIE);
        target.setInstance(inst, new Pos(8.5, 64, 10.5)).join();
        bystander.setInstance(inst, new Pos(10.5, 64, 10.5)).join();
        target.getAttribute(Attribute.MAX_HEALTH).setBaseValue(100);
        target.setHealth(100f);
        try {
            attacker.player.setItemInMainHand(ItemStack.of(Material.MACE));
            attacker.player.addPacketToQueue(new ClientTeleportConfirmPacket(attacker.player.getLastSentTeleportId(), attacker.player.getPosition()));
            attacker.player.addPacketToQueue(new ClientPlayerPositionPacket(new Pos(8.5, 70, 8.5), (byte) 0));
            attacker.player.addPacketToQueue(new ClientPlayerPositionPacket(new Pos(8.5, 66, 8.5), (byte) 0));
            attacker.player.interpretPacketQueue();
            assertEquals(4f, FallDamage.fallDistance(attacker.player), 1e-4);
            polyp.module(AttackSystem.class).apply(new AttackSnapshot(attacker.player, target, null));
            // (6 + 12 + 2 x 1) x 1.5 crit, less 2 armor's floor of 1.6%
            assertEquals(100f - 30f * 0.984f, target.getHealth(), 1e-3);
            assertEquals(0f, FallDamage.fallDistance(attacker.player));
            Vec shoved = bystander.getVelocity();
            assertTrue(shoved.x() > 0 && shoved.y() > 0, shoved.toString());
        } finally {
            attacker.player.remove();
            target.remove();
            bystander.remove();
        }
    }
    @Test
    void spearJabPiercesTheLine() {
        Instance inst = flatInstance(Vanilla.profile());
        FakePlayer attacker = FakePlayer.connect(inst, new Pos(8.5, 64, 8.5, 0f, 0f), "MaSpear");
        LivingEntity first = new LivingEntity(EntityType.ZOMBIE);
        LivingEntity second = new LivingEntity(EntityType.ZOMBIE);
        LivingEntity aside = new LivingEntity(EntityType.ZOMBIE);
        LivingEntity close = new LivingEntity(EntityType.ZOMBIE);
        first.setInstance(inst, new Pos(8.5, 64, 11.0)).join();
        second.setInstance(inst, new Pos(8.5, 64, 12.0)).join();
        aside.setInstance(inst, new Pos(11.5, 64, 11.0)).join();
        close.setInstance(inst, new Pos(8.5, 64, 9.5)).join();
        for (LivingEntity e : new LivingEntity[]{first, second, aside, close}) e.setHealth(20f);
        try {
            attacker.player.setItemInMainHand(ItemStack.of(Material.IRON_SPEAR));
            EventDispatcher.call(new PlayerStabEvent(attacker.player));
            assertTrue(first.getHealth() < 20f);
            assertTrue(second.getHealth() < 20f);
            assertEquals(20f, aside.getHealth());
            // inside the spear's 2 block minimum reach
            assertEquals(20f, close.getHealth());
        } finally {
            attacker.player.remove();
            for (LivingEntity e : new LivingEntity[]{first, second, aside, close}) e.remove();
        }
    }

    @Test
    void spearSwingIsNotAHit() {
        Instance inst = flatInstance(Vanilla.profile());
        FakePlayer attacker = FakePlayer.connect(inst, new Pos(8.5, 64, 8.5, 0f, 0f), "MaSpear2");
        LivingEntity target = new LivingEntity(EntityType.ZOMBIE);
        target.setInstance(inst, new Pos(8.5, 64, 10.5)).join();
        target.setHealth(20f);
        try {
            attacker.player.setItemInMainHand(ItemStack.of(Material.IRON_SPEAR));
            polyp.module(AttackSystem.class).apply(new AttackSnapshot(attacker.player, target, null));
            assertEquals(20f, target.getHealth());
        } finally {
            attacker.player.remove();
            target.remove();
        }
    }
    @Test
    void spearChargeHitsAtSpeed() {
        Instance inst = flatInstance(Vanilla.profile());
        FakePlayer attacker = FakePlayer.connect(inst, new Pos(8.5, 64, 8.5, 0f, 0f), "MaCharge");
        LivingEntity target = new LivingEntity(EntityType.ZOMBIE);
        target.setInstance(inst, new Pos(8.5, 64, 12.5)).join();
        target.getAttribute(Attribute.MAX_HEALTH).setBaseValue(100);
        target.setHealth(100f);
        try {
            attacker.player.setItemInMainHand(ItemStack.of(Material.IRON_SPEAR));
            attacker.player.refreshItemUse(PlayerHand.MAIN, 72000);
            for (int i = 0; i < 13; i++) attacker.player.tick(i);
            attacker.player.addPacketToQueue(new ClientTeleportConfirmPacket(attacker.player.getLastSentTeleportId(), attacker.player.getPosition()));
            attacker.player.addPacketToQueue(new ClientPlayerPositionPacket(new Pos(8.5, 64, 8.6), (byte) 1));
            attacker.player.addPacketToQueue(new ClientPlayerPositionPacket(new Pos(8.5, 64, 9.0), (byte) 1));
            attacker.player.interpretPacketQueue();
            assertTrue(attacker.player.getCurrentItemUseTime() >= 12, "use time " + attacker.player.getCurrentItemUseTime());
            Attack.ruleset().create(services).kineticTick(attacker.player);
            // 1 base + floor(8 b/s x 0.95), less 2 armor's floor
            assertEquals(100f - 8f * 0.984f, target.getHealth(), 1e-3);
            Attack.ruleset().create(services).kineticTick(attacker.player);
            assertEquals(100f - 8f * 0.984f, target.getHealth(), 1e-3, "contact cooldown");
        } finally {
            attacker.player.remove();
            target.remove();
        }
    }
    @Test
    void riptideSpinHitsWhatItTouches() {
        Instance inst = flatInstance(Vanilla.profile());
        for (int x = 6; x <= 11; x++) for (int z = 6; z <= 11; z++) inst.setBlock(x, 64, z, Block.WATER);
        FakePlayer attacker = FakePlayer.connect(inst, new Pos(8.5, 64, 8.5, 0f, 0f), "MaRiptide");
        LivingEntity target = new LivingEntity(EntityType.ZOMBIE);
        target.setInstance(inst, new Pos(8.5, 64, 9.0)).join();
        target.setHealth(20f);
        ItemStack trident = ItemStack.of(Material.TRIDENT).with(DataComponents.ENCHANTMENTS,
                new EnchantmentList(Enchantment.RIPTIDE, 3));
        try {
            attacker.player.setItemInMainHand(trident);
            var release = new PlayerCancelItemUseEvent(attacker.player,
                    PlayerHand.MAIN, trident, 15);
            EventDispatcher.call(release);
            assertTrue(release.isRiptideSpinAttack());
            assertTrue(Riptide.spinning(attacker.player));
            Riptide.tick(attacker.player, polyp.module(AttackSystem.class));
            assertTrue(target.getHealth() < 20f);
            assertFalse(Riptide.spinning(attacker.player));
        } finally {
            attacker.player.remove();
            target.remove();
        }
    }

    @Test
    void maceSmashEvent() {
        Instance inst = flatInstance(Vanilla.profile());
        FakePlayer attacker = FakePlayer.connect(inst, new Pos(8.5, 65, 8.5, 0f, 0f), "MaMaceEv");
        LivingEntity target = new LivingEntity(EntityType.ZOMBIE);
        LivingEntity bystander = new LivingEntity(EntityType.ZOMBIE);
        target.setInstance(inst, new Pos(8.5, 64, 10.5)).join();
        bystander.setInstance(inst, new Pos(10.5, 64, 10.5)).join();
        target.getAttribute(Attribute.MAX_HEALTH).setBaseValue(100);
        target.setHealth(100f);
        EventNode<Event> node = EventNode.all("test-mace").addListener(MaceSmashEvent.class, e -> {
            e.bonus(0f);
            e.shove(false);
        });
        MinecraftServer.getGlobalEventHandler().addChild(node);
        try {
            attacker.player.setItemInMainHand(ItemStack.of(Material.MACE));
            attacker.player.addPacketToQueue(new ClientTeleportConfirmPacket(attacker.player.getLastSentTeleportId(), attacker.player.getPosition()));
            attacker.player.addPacketToQueue(new ClientPlayerPositionPacket(new Pos(8.5, 70, 8.5), (byte) 0));
            attacker.player.addPacketToQueue(new ClientPlayerPositionPacket(new Pos(8.5, 66, 8.5), (byte) 0));
            attacker.player.interpretPacketQueue();
            polyp.module(AttackSystem.class).apply(new AttackSnapshot(attacker.player, target, null));
            assertEquals(100f - 9f * 0.984f, target.getHealth(), 1e-3);
            assertEquals(Vec.ZERO, bystander.getVelocity());
        } finally {
            MinecraftServer.getGlobalEventHandler().removeChild(node);
            attacker.player.remove();
            target.remove();
            bystander.remove();
        }
    }

    @Test
    void riptideEventCancels() {
        Instance inst = flatInstance(Vanilla.profile());
        for (int x = 6; x <= 11; x++) for (int z = 6; z <= 11; z++) inst.setBlock(x, 64, z, Block.WATER);
        FakePlayer attacker = FakePlayer.connect(inst, new Pos(8.5, 64, 8.5, 0f, 0f), "MaRipEv");
        ItemStack trident = ItemStack.of(Material.TRIDENT).with(DataComponents.ENCHANTMENTS,
                new EnchantmentList(Enchantment.RIPTIDE, 3));
        EventNode<Event> node = EventNode.all("test-riptide").addListener(RiptideEvent.class, e -> e.setCancelled(true));
        MinecraftServer.getGlobalEventHandler().addChild(node);
        try {
            attacker.player.setItemInMainHand(trident);
            var release = new PlayerCancelItemUseEvent(attacker.player, PlayerHand.MAIN, trident, 15);
            EventDispatcher.call(release);
            assertFalse(release.isRiptideSpinAttack());
            assertFalse(Riptide.spinning(attacker.player));
        } finally {
            MinecraftServer.getGlobalEventHandler().removeChild(node);
            attacker.player.remove();
        }
    }

    @Test
    void riptideNeedsWater() {
        Instance inst = flatInstance(Vanilla.profile());
        FakePlayer attacker = FakePlayer.connect(inst, new Pos(8.5, 64, 8.5, 0f, 0f), "MaDry");
        ItemStack trident = ItemStack.of(Material.TRIDENT).with(DataComponents.ENCHANTMENTS,
                new EnchantmentList(Enchantment.RIPTIDE, 1));
        try {
            attacker.player.setItemInMainHand(trident);
            var use = new PlayerUseItemEvent(attacker.player,
                    PlayerHand.MAIN, trident, 0);
            EventDispatcher.call(use);
            assertTrue(use.isCancelled());
        } finally {
            attacker.player.remove();
        }
    }
    @Test
    void riptideRain() {
        Instance inst = flatInstance(Vanilla.profile());
        inst.setWeather(new Weather(1f, 0f));
        FakePlayer attacker = FakePlayer.connect(inst, new Pos(8.5, 64, 8.5, 0f, 0f), "MaRain");
        try {
            assertFalse(riptideUseRefused(attacker), "open sky in rain");
            inst.setBlock(8, 80, 8, Block.STONE);
            assertTrue(riptideUseRefused(attacker), "roofed");
            inst.setBlock(8, 80, 8, Block.AIR);
            for (int y = 60; y < 70; y++) inst.setBiome(8, y, 8, Biome.DESERT);
            assertTrue(riptideUseRefused(attacker), "desert");
        } finally {
            attacker.player.remove();
        }
    }

    @Test
    void riptideConditionIsConfig() {
        var anywhere = Attack.riptide().toBuilder().canDraw((p, i) -> true).build();
        Instance inst = flatInstance(Vanilla.profile().toBuilder()
                .mutate(MechanicsKeys.ATTACK, c -> c.toBuilder().riptide(anywhere).build())
                .build());
        FakePlayer attacker = FakePlayer.connect(inst, new Pos(8.5, 64, 8.5, 0f, 0f), "MaAnywhere");
        try {
            assertFalse(riptideUseRefused(attacker));
        } finally {
            attacker.player.remove();
        }
    }

    private static boolean riptideUseRefused(FakePlayer attacker) {
        ItemStack trident = ItemStack.of(Material.TRIDENT).with(DataComponents.ENCHANTMENTS,
                new EnchantmentList(Enchantment.RIPTIDE, 1));
        attacker.player.setItemInMainHand(trident);
        var use = new PlayerUseItemEvent(attacker.player,
                PlayerHand.MAIN, trident, 0);
        EventDispatcher.call(use);
        return use.isCancelled();
    }

    @Test
    void windBurstThrowsTheSmasher() {
        Instance inst = flatInstance(Vanilla.profile());
        FakePlayer attacker = FakePlayer.connect(inst, new Pos(8.5, 65, 8.5, 0f, 0f), "MaBurst");
        LivingEntity target = new LivingEntity(EntityType.ZOMBIE);
        target.setInstance(inst, new Pos(8.5, 64, 10.5)).join();
        target.getAttribute(Attribute.MAX_HEALTH).setBaseValue(100);
        target.setHealth(100f);
        try {
            attacker.player.setItemInMainHand(ItemStack.of(Material.MACE).with(DataComponents.ENCHANTMENTS,
                    new EnchantmentList(Enchantment.WIND_BURST, 1)));
            attacker.player.addPacketToQueue(new ClientTeleportConfirmPacket(attacker.player.getLastSentTeleportId(), attacker.player.getPosition()));
            attacker.player.addPacketToQueue(new ClientPlayerPositionPacket(new Pos(8.5, 70, 8.5), (byte) 0));
            attacker.player.addPacketToQueue(new ClientPlayerPositionPacket(new Pos(8.5, 66, 8.5), (byte) 0));
            attacker.player.interpretPacketQueue();
            polyp.module(AttackSystem.class).apply(new AttackSnapshot(attacker.player, target, null));
            assertTrue(attacker.sent(ExplosionPacket.class).stream()
                    .anyMatch(p -> p.particle() == Particle.GUST_EMITTER_LARGE));
            assertFalse(attacker.sent(EntityImpulsePacket.class).isEmpty());
        } finally {
            attacker.player.remove();
            target.remove();
        }
    }

    private static RegistryKey<DamageType> typeOf(Runnable hit) {
        AtomicReference<RegistryKey<DamageType>> type = new AtomicReference<>();
        EventNode<Event> node = EventNode.all("ma-type");
        node.addListener(DamageAppliedEvent.class, e -> type.set(e.snapshot().minecraftType()));
        MinecraftServer.getGlobalEventHandler().addChild(node);
        try {
            hit.run();
        } finally {
            MinecraftServer.getGlobalEventHandler().removeChild(node);
        }
        return type.get();
    }

    @Test
    void spearHitIsTheSpearType() {
        Instance inst = flatInstance(Vanilla.profile());
        FakePlayer attacker = FakePlayer.connect(inst, new Pos(8.5, 64, 8.5, 0f, 0f), "MaSpType");
        LivingEntity target = new LivingEntity(EntityType.ZOMBIE);
        target.setInstance(inst, new Pos(8.5, 64, 11.0)).join();
        target.setHealth(20f);
        try {
            attacker.player.setItemInMainHand(ItemStack.of(Material.IRON_SPEAR));
            assertEquals(DamageType.SPEAR, typeOf(() -> EventDispatcher.call(new PlayerStabEvent(attacker.player))));
            // #no_knockback: no hurt push, only the 0.4 along the yaw
            assertEquals(0.4, target.getVelocity().z() / ServerFlag.SERVER_TICKS_PER_SECOND, 1e-6);
        } finally {
            attacker.player.remove();
            target.remove();
        }
    }

    @Test
    void maceSmashIsItsType() {
        Instance inst = flatInstance(Vanilla.profile());
        FakePlayer attacker = FakePlayer.connect(inst, new Pos(8.5, 65, 8.5, 0f, 0f), "MaMcType");
        LivingEntity target = new LivingEntity(EntityType.ZOMBIE);
        target.setInstance(inst, new Pos(8.5, 64, 10.5)).join();
        target.getAttribute(Attribute.MAX_HEALTH).setBaseValue(100);
        target.setHealth(100f);
        try {
            attacker.player.setItemInMainHand(ItemStack.of(Material.MACE));
            assertEquals(DamageType.PLAYER_ATTACK, typeOf(() -> polyp.module(AttackSystem.class)
                    .apply(new AttackSnapshot(attacker.player, target, null))), "no fall, no smash");
            AttackStrengthTracker.reset(attacker.player);
            attacker.player.addPacketToQueue(new ClientTeleportConfirmPacket(attacker.player.getLastSentTeleportId(), attacker.player.getPosition()));
            attacker.player.addPacketToQueue(new ClientPlayerPositionPacket(new Pos(8.5, 70, 8.5), (byte) 0));
            attacker.player.addPacketToQueue(new ClientPlayerPositionPacket(new Pos(8.5, 66, 8.5), (byte) 0));
            attacker.player.interpretPacketQueue();
            for (int i = 0; i < 40; i++) attacker.player.tick(i);
            assertEquals(DamageType.MACE_SMASH, typeOf(() -> polyp.module(AttackSystem.class)
                    .apply(new AttackSnapshot(attacker.player, target, null))));
        } finally {
            attacker.player.remove();
            target.remove();
        }
    }

    private static Vec lungeOf(int food, String name) {
        Instance inst = flatInstance(Vanilla.profile());
        FakePlayer attacker = FakePlayer.connect(inst, new Pos(8.5, 64, 8.5, 0f, 0f), name);
        try {
            attacker.player.setFood(food);
            attacker.player.setItemInMainHand(ItemStack.of(Material.IRON_SPEAR).with(DataComponents.ENCHANTMENTS,
                    new EnchantmentList(Enchantment.LUNGE, 2)));
            attacker.sent.clear();
            EventDispatcher.call(new PlayerStabEvent(attacker.player));
            return attacker.sent(EntityVelocityPacket.class).stream()
                    .filter(p -> p.entityId() == attacker.player.getEntityId())
                    .map(EntityVelocityPacket::velocity).reduce((a, b) -> b).orElse(null);
        } finally {
            attacker.player.remove();
        }
    }

    @Test
    void lungeThrowsTheJabber() {
        Vec thrown = lungeOf(20, "MaLunge");
        assertTrue(thrown != null, "a velocity to the jabber");
        // 0.458 a level along the look, flat
        assertEquals(0.916, thrown.z(), 0.01);
        assertEquals(0.0, thrown.x(), 0.01);
        assertEquals(null, lungeOf(6, "MaLungeHungry"), "below 7 food a survival player stays put");
    }

    // the ray runs at x 8.95, the body starts at 9.01: inside the spear's 0.125 margin only
    private static boolean marginJabLands(boolean wall, String name) {
        Instance inst = flatInstance(Vanilla.profile());
        FakePlayer attacker = FakePlayer.connect(inst, new Pos(8.95, 64, 8.5, 0f, 0f), name);
        LivingEntity target = new LivingEntity(EntityType.ZOMBIE);
        target.setInstance(inst, new Pos(9.31, 64, 11.0)).join();
        target.setHealth(20f);
        if (wall) inst.setBlock(9, 65, 10, Block.STONE);
        try {
            attacker.player.setItemInMainHand(ItemStack.of(Material.IRON_SPEAR));
            EventDispatcher.call(new PlayerStabEvent(attacker.player));
            return target.getHealth() < 20f;
        } finally {
            attacker.player.remove();
            target.remove();
        }
    }

    @Test
    void spearMarginStopsAtABlock() {
        assertTrue(marginJabLands(false, "MaMargin"));
        assertFalse(marginJabLands(true, "MaMarginW"), "a block between the margin and the body");
    }
}
