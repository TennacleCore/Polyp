package io.github.term4.polyp.mechanics.projectile;

import io.github.term4.polyp.Polyp;
import io.github.term4.polyp.mechanics.blocking.BlockingSystem;
import io.github.term4.polyp.mechanics.damage.DamageSystem;
import io.github.term4.polyp.mechanics.projectile.entities.ProjectileEntity;
import io.github.term4.polyp.mechanics.projectile.types.Egg;
import io.github.term4.polyp.mechanics.projectile.types.IceBall;
import io.github.term4.polyp.mechanics.projectile.types.ProjectileType;
import io.github.term4.polyp.mechanics.projectile.types.Snowball;
import io.github.term4.polyp.presets.vanilla.Projectiles;
import io.github.term4.polyp.presets.vanilla.Vanilla;
import io.github.term4.polyp.testsupport.FakePlayer;
import io.github.term4.polyp.testsupport.HeadlessServerTest;
import net.kyori.adventure.sound.Sound;
import net.minestom.server.MinecraftServer;
import net.minestom.server.coordinate.Pos;
import net.minestom.server.event.EventDispatcher;
import net.minestom.server.event.player.PlayerUseItemEvent;
import net.minestom.server.entity.PlayerHand;
import net.minestom.server.instance.Instance;
import net.minestom.server.item.ItemStack;
import net.minestom.server.item.Material;
import net.minestom.server.network.packet.server.play.EntityVelocityPacket;
import net.minestom.server.network.packet.server.play.SoundEffectPacket;
import net.minestom.server.sound.SoundEvent;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** 26.4 throws at players: a 0-damage one lands only from a {@code #knocks_back_players_even_with_zero_damage} item. */
class ThrownHitTest extends HeadlessServerTest {

    private static final AtomicInteger IDS = new AtomicInteger();

    @BeforeAll
    static void install() {
        if (services.blocking() == null) BlockingSystem.install(polyp);
    }

    private record Hit(FakePlayer victim, boolean pushed, ProjectileEntity shot) {}

    private static Hit throwAt(ProjectileType type, boolean shield) {
        Instance inst = flatInstance(Vanilla.profile());
        int id = IDS.incrementAndGet();
        FakePlayer thrower = FakePlayer.connect(inst, new Pos(8.5, 64, 4.5, 0f, 0f), "Zt" + id);
        FakePlayer victim = FakePlayer.connect(inst, new Pos(8.5, 64, 8.5, 180f, 0f), "Zv" + id);
        if (shield) {
            victim.player.setItemInHand(PlayerHand.OFF, ItemStack.of(Material.SHIELD));
            victim.player.refreshItemUse(PlayerHand.OFF, 72000);
            for (int i = 0; i < 6; i++) victim.player.tick(TimeUnit.NANOSECONDS.toMillis(System.nanoTime()));
        }
        victim.sent.clear();
        ProjectileEntity shot = new ProjectileSystem(Polyp.getInstance(), Projectiles.config())
                .launch(ProjectileSnapshot.of(thrower.player, type));
        awaitSpawn(shot);
        for (int tick = 1; tick <= 10 && !shot.isRemoved(); tick++) shot.tick(tick * 50L);
        assertTrue(shot.isRemoved(), "the throw reached the victim");
        inst.tick(System.currentTimeMillis()); // a ticked hit's velocity goes out next tick
        boolean pushed = victim.sent(EntityVelocityPacket.class).stream().anyMatch(v -> v.entityId() == victim.player.getEntityId());
        return new Hit(victim, pushed, shot);
    }

    @Test
    void snowballKnocksBack() {
        Hit hit = throwAt(Snowball.INSTANCE, false);
        assertTrue(hit.pushed());
        assertTrue(DamageSystem.isInvulnerableToDamage(hit.victim().player));
    }

    @Test
    void eggDoesNot() {
        Hit hit = throwAt(Egg.INSTANCE, false);
        assertFalse(hit.pushed());
        assertFalse(DamageSystem.isInvulnerableToDamage(hit.victim().player));
    }

    @Test
    void shieldTakesSnowball() {
        Hit hit = throwAt(Snowball.INSTANCE, true);
        assertFalse(hit.pushed());
        assertEquals(20f, hit.victim().player.getHealth());
    }

    @Test
    void iceBallHurts() {
        Hit hit = throwAt(IceBall.INSTANCE, false);
        assertTrue(hit.pushed());
        assertEquals(18f, hit.victim().player.getHealth()); // ceil(~1.5 b/t x 1.3)
    }

    @Test
    void iceBallThrowSound() {
        Instance inst = flatInstance(Vanilla.profile());
        var system = new ProjectileSystem(Polyp.getInstance(), Projectiles.config());
        system.registerVanillaDefaults();
        system.enable(IceBall.KEY);
        var handler = MinecraftServer.getGlobalEventHandler();
        handler.addChild(system.node());
        FakePlayer thrower = FakePlayer.connect(inst, new Pos(8.5, 64, 4.5), "Zt" + IDS.incrementAndGet());
        try {
            ItemStack balls = ItemStack.of(Material.ICE_BALL, 16);
            thrower.player.setItemInMainHand(balls);
            thrower.sent.clear();
            EventDispatcher.call(new PlayerUseItemEvent(thrower.player, PlayerHand.MAIN, balls, 0));
            SoundEffectPacket s = onlySound(thrower, SoundEvent.ENTITY_ICE_BALL_THROW);
            assertEquals(Sound.Source.PLAYER, s.source());
            assertVanillaThrowRoll(s);
        } finally {
            thrower.player.remove();
            system.disable(IceBall.KEY);
            handler.removeChild(system.node());
        }
    }

    @Test
    void iceBallBreakSound() {
        Hit hit = throwAt(IceBall.INSTANCE, false);
        SoundEffectPacket s = onlySound(hit.victim(), SoundEvent.ENTITY_ICE_BALL_BREAK);
        assertEquals(Sound.Source.NEUTRAL, s.source());
        assertVanillaThrowRoll(s);
        Pos at = hit.shot().impactPosition();
        assertEquals(at.x(), s.origin().x(), 1e-6);
        assertEquals(at.y(), s.origin().y(), 1e-6);
        assertEquals(at.z(), s.origin().z(), 1e-6);
    }

    @Test
    void shieldedIceBallStillBreaks() { // vanilla's onHit sounds whatever hurtServer returned
        Hit hit = throwAt(IceBall.INSTANCE, true);
        assertEquals(20f, hit.victim().player.getHealth());
        onlySound(hit.victim(), SoundEvent.ENTITY_ICE_BALL_BREAK);
    }

    private static SoundEffectPacket onlySound(FakePlayer to, SoundEvent event) {
        List<SoundEffectPacket> found = to.sent(SoundEffectPacket.class).stream().filter(s -> s.soundEvent() == event).toList();
        assertEquals(1, found.size(), event.name());
        return found.getFirst();
    }

    // 0.5 volume, pitch 0.4 / (rand * 0.4 + 0.8)
    private static void assertVanillaThrowRoll(SoundEffectPacket s) {
        assertEquals(0.5f, s.volume());
        assertTrue(s.pitch() > 1 / 3f - 1e-4 && s.pitch() <= 0.5f + 1e-4, "pitch " + s.pitch());
    }
}
