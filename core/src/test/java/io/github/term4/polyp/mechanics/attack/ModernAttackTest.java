package io.github.term4.polyp.mechanics.attack;

import io.github.term4.polyp.api.event.attack.AttackEvent;
import io.github.term4.polyp.presets.vanilla.Vanilla;
import io.github.term4.polyp.testsupport.FakePlayer;
import io.github.term4.polyp.testsupport.HeadlessServerTest;
import io.github.term4.polyp.tracking.AttackStrengthTracker;
import net.minestom.server.MinecraftServer;
import net.minestom.server.coordinate.Pos;
import net.minestom.server.entity.EntityType;
import net.minestom.server.entity.LivingEntity;
import net.minestom.server.instance.Instance;
import net.minestom.server.item.ItemStack;
import net.minestom.server.item.Material;
import net.minestom.server.network.packet.client.play.ClientPlayerPositionPacket;
import net.minestom.server.network.packet.server.play.ParticlePacket;
import net.minestom.server.particle.Particle;
import net.minestom.server.network.packet.client.play.ClientTeleportConfirmPacket;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import io.github.term4.polyp.mechanics.damage.types.fall.FallDamage;
import net.minestom.server.coordinate.Vec;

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
        target.getAttribute(net.minestom.server.entity.attribute.Attribute.MAX_HEALTH).setBaseValue(100);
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
            net.minestom.server.event.EventDispatcher.call(new net.minestom.server.event.player.PlayerStabEvent(attacker.player));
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
        target.getAttribute(net.minestom.server.entity.attribute.Attribute.MAX_HEALTH).setBaseValue(100);
        target.setHealth(100f);
        try {
            attacker.player.setItemInMainHand(ItemStack.of(Material.IRON_SPEAR));
            attacker.player.refreshItemUse(net.minestom.server.entity.PlayerHand.MAIN, 72000);
            for (int i = 0; i < 13; i++) attacker.player.tick(i);
            attacker.player.addPacketToQueue(new ClientTeleportConfirmPacket(attacker.player.getLastSentTeleportId(), attacker.player.getPosition()));
            attacker.player.addPacketToQueue(new ClientPlayerPositionPacket(new Pos(8.5, 64, 8.6), (byte) 1));
            attacker.player.addPacketToQueue(new ClientPlayerPositionPacket(new Pos(8.5, 64, 9.0), (byte) 1));
            attacker.player.interpretPacketQueue();
            assertTrue(attacker.player.getCurrentItemUseTime() >= 12, "use time " + attacker.player.getCurrentItemUseTime());
            io.github.term4.polyp.presets.vanilla.Attack.ruleset().create(services).kineticTick(attacker.player);
            // 1 base + floor(8 b/s x 0.95), less 2 armor's floor
            assertEquals(100f - 8f * 0.984f, target.getHealth(), 1e-3);
            io.github.term4.polyp.presets.vanilla.Attack.ruleset().create(services).kineticTick(attacker.player);
            assertEquals(100f - 8f * 0.984f, target.getHealth(), 1e-3, "contact cooldown");
        } finally {
            attacker.player.remove();
            target.remove();
        }
    }
}
