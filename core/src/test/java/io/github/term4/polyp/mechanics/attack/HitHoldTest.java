package io.github.term4.polyp.mechanics.attack;

import io.github.term4.polyp.MechanicsKeys;
import io.github.term4.polyp.MechanicsProfile;
import io.github.term4.polyp.platform.player.PacketDelay;
import io.github.term4.polyp.platform.player.PlayerConfig;
import io.github.term4.polyp.mechanics.damage.DamageConfig;
import io.github.term4.polyp.mechanics.damage.DamageSnapshot;
import io.github.term4.polyp.mechanics.damage.types.generic.GenericDamage;
import io.github.term4.polyp.mechanics.damage.types.melee.MeleeDamage;
import io.github.term4.polyp.mechanics.damage.types.melee.MeleeDamageConfig;
import io.github.term4.polyp.mechanics.explosion.ExplosionSystem;
import net.minestom.server.entity.Player;
import net.minestom.server.network.packet.server.play.ExplosionPacket;
import io.github.term4.polyp.presets.hypixel.Explosion;
import io.github.term4.polyp.presets.vanilla18.Vanilla18;
import io.github.term4.polyp.testsupport.FakePlayer;
import io.github.term4.polyp.testsupport.HeadlessServerTest;
import net.minestom.server.MinecraftServer;
import net.minestom.server.coordinate.Pos;
import net.minestom.server.coordinate.Vec;
import net.kyori.adventure.sound.Sound;
import net.minestom.server.instance.Instance;
import net.minestom.server.sound.SoundEvent;
import net.minestom.server.network.ConnectionState;
import net.minestom.server.network.packet.client.common.ClientPongPacket;
import net.minestom.server.network.packet.client.play.ClientPunchPacket;
import net.minestom.server.network.packet.client.play.ClientPlayerPositionStatusPacket;
import net.minestom.server.network.packet.server.SendablePacket;
import net.minestom.server.network.packet.server.ServerPacket;
import net.minestom.server.network.packet.server.common.PingPacket;
import net.minestom.server.network.packet.server.play.ChangeGameStatePacket;
import net.minestom.server.network.packet.server.play.DamageEventPacket;
import net.minestom.server.network.packet.server.play.EntityVelocityPacket;
import net.minestom.server.network.packet.server.play.SoundEffectPacket;
import net.minestom.server.network.packet.server.play.UpdateHealthPacket;
import org.jetbrains.annotations.Nullable;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Hypixel's hit (captured 2026-10-01, 2026-12-06): viewers see the flash at once, each player takes the rest when next heard. */
class HitHoldTest extends HeadlessServerTest {

    private static final long SILENT_MS = 45;

    @BeforeAll
    static void installAttack() {
        AttackSystem.install(polyp);
    }

    private record Duo(FakePlayer attacker, FakePlayer victim) {
        void remove() {
            attacker.player.remove();
            victim.player.remove();
        }

        boolean held() {
            return victim.sent(EntityVelocityPacket.class).isEmpty();
        }
    }

    private enum Before { HEARD, SILENT }

    private static Duo hit(@Nullable PacketDelay delay, boolean tickPing, Before before, String tag) throws InterruptedException {
        return hit(DamageConfig.builder(Vanilla18.damage()).hitHold(delay).build(), tickPing, before, tag);
    }

    private static Duo hit(DamageConfig damage, boolean tickPing, Before before, String tag) throws InterruptedException {
        MechanicsProfile.Builder profile = MechanicsProfile.builder()
                .set(MechanicsKeys.ATTACK, Vanilla18.attack()).set(MechanicsKeys.DAMAGE, damage);
        if (tickPing) profile.set(MechanicsKeys.PLAYER, PlayerConfig.builder().tickPing(true).build());
        Instance inst = flatInstance(profile.build());
        FakePlayer attacker = FakePlayer.connect(inst, new Pos(8.5, 64, 8.5, 0f, 0f), "Ha" + tag);
        FakePlayer victim = FakePlayer.connect(inst, new Pos(8.5, 64, 10.5), "Hv" + tag);
        victim.player.setHealth(20f);
        if (before == Before.SILENT) Thread.sleep(SILENT_MS);
        else victim.player.addPacketToQueue(new ClientPunchPacket());
        attacker.sent.clear();
        victim.sent.clear();
        polyp.module(AttackSystem.class).apply(new AttackSnapshot(attacker.player, victim.player, null));
        return new Duo(attacker, victim);
    }

    private static Duo hit(@Nullable PacketDelay delay, String tag) throws InterruptedException {
        return hit(delay, false, Before.HEARD, tag);
    }

    @Test
    void theVictimWaitsToMove() throws InterruptedException {
        Duo d = hit(PacketDelay.NEXT_PACKET, "Wait");
        try {
            assertEquals(1, d.attacker().sent(DamageEventPacket.class).size(), "the attacker sees the flash at once");
            assertTrue(d.attacker().sent(SoundEffectPacket.class).isEmpty(), "the hurt sound waits");
            assertTrue(d.held(), "no knockback yet");
            assertTrue(d.victim().sent(UpdateHealthPacket.class).isEmpty(), "no health yet");
            d.victim().player.addPacketToQueue(new ClientPlayerPositionStatusPacket(true, false));
            assertEquals(1, d.victim().sent(EntityVelocityPacket.class).size(), "the knockback rides the move");
            assertEquals(1, d.victim().sent(DamageEventPacket.class).size(), "the hurt with it");
            assertFalse(d.victim().sent(UpdateHealthPacket.class).isEmpty(), "the health with it");
            assertTrue(d.attacker().sent(SoundEffectPacket.class).isEmpty(), "the attacker's share is not the victim's to release");
        } finally {
            d.remove();
        }
    }

    @Test
    void theAttackerWaitsAlone() throws InterruptedException {
        Duo d = hit(PacketDelay.NEXT_PACKET, "Alone");
        try {
            d.attacker().player.sendPacket(new ChangeGameStatePacket(ChangeGameStatePacket.Reason.BEGIN_RAINING, 0f));
            assertEquals(1, d.attacker().sent(ChangeGameStatePacket.class).size(), "nothing else of theirs waits");
            assertTrue(d.attacker().sent(SoundEffectPacket.class).isEmpty());
            d.attacker().player.addPacketToQueue(new ClientPlayerPositionStatusPacket(true, false));
            assertFalse(d.attacker().sent(SoundEffectPacket.class).isEmpty(), "out with their own packet");
            assertTrue(d.held(), "the victim still waits");
        } finally {
            d.remove();
        }
    }

    @Test
    void aStillAttackerStillHearsIt() throws InterruptedException {
        Duo d = hit(PacketDelay.NEXT_PACKET, "StillA");
        try {
            assertTrue(timesOut(d.attacker(), SoundEffectPacket.class));
        } finally {
            d.remove();
        }
    }

    @Test
    void anyPacketReleasesIt() throws InterruptedException {
        Duo d = hit(PacketDelay.NEXT_PACKET, "AnyIn");
        try {
            d.victim().player.addPacketToQueue(new ClientPunchPacket());
            assertFalse(d.held());
        } finally {
            d.remove();
        }
    }

    @Test
    void aPingAnswerReleasesIt() throws InterruptedException {
        Duo d = hit(PacketDelay.NEXT_PACKET, "Pong");
        try {
            assertTrue(d.held());
            d.victim().player.addPacketToQueue(new ClientPongPacket(-7));
            assertEquals(1, d.victim().sent(EntityVelocityPacket.class).size());
        } finally {
            d.remove();
        }
    }

    @Test
    void theCutoffBeatsTheTick() throws InterruptedException {
        Duo d = hit(PacketDelay.NEXT_PACKET, "Cut");
        try {
            assertTrue(d.held());
            assertTrue(timesOut(d.victim(), EntityVelocityPacket.class), "out without a tick");
        } finally {
            d.remove();
        }
    }

    @Test
    void aStillVictimStillGetsIt() throws InterruptedException {
        Duo d = hit(PacketDelay.NEXT_PACKET, "Still");
        try {
            assertTrue(d.held());
            assertTrue(timesOut(d.victim(), EntityVelocityPacket.class));
            assertEquals(1, d.victim().sent(EntityVelocityPacket.class).size());
        } finally {
            d.remove();
        }
    }

    @Test
    void aSilentVictimGetsItNow() throws InterruptedException {
        Duo d = hit(PacketDelay.NEXT_PACKET, true, Before.SILENT, "Quiet");
        try {
            assertFalse(d.held());
        } finally {
            d.remove();
        }
    }

    @Test
    void aHeardVictimWaits() throws InterruptedException {
        Duo d = hit(PacketDelay.NEXT_PACKET, true, Before.HEARD, "Heard");
        try {
            assertTrue(d.held());
        } finally {
            d.remove();
        }
    }

    @Test
    void silenceNeedsTheTickPing() throws InterruptedException {
        Duo d = hit(PacketDelay.NEXT_PACKET, false, Before.SILENT, "NoPing");
        try {
            assertTrue(d.held());
        } finally {
            d.remove();
        }
    }

    @Test
    void thePingSitsInTickOrder() throws InterruptedException {
        Duo d = hit(PacketDelay.NEXT_PACKET, true, Before.HEARD, "Ride");
        try {
            assertTrue(d.victim().sent(PingPacket.class).isEmpty(), "held with the hit");
            d.victim().player.addPacketToQueue(new ClientPlayerPositionStatusPacket(true, false));
            assertEquals(1, d.victim().sent(PingPacket.class).size());
            int ping = indexOf(d.victim(), PingPacket.class);
            assertTrue(indexOf(d.victim(), EntityVelocityPacket.class) < ping, "after the knockback");
            assertTrue(ping < indexOf(d.victim(), UpdateHealthPacket.class), "before the health");
            // the server scheduler, not the victim's: its tick doesn't touch the hold
            MinecraftServer.getSchedulerManager().processTick();
            MinecraftServer.getSchedulerManager().processTickEnd();
            assertEquals(1, d.victim().sent(PingPacket.class).size(), "one ping a tick");
        } finally {
            d.remove();
        }
    }

    @Test
    void aStateChangeFlushesIt() throws InterruptedException {
        Duo d = hit(PacketDelay.NEXT_PACKET, "Flush");
        try {
            d.victim().player.sendPacket(new ChangeGameStatePacket(ChangeGameStatePacket.Reason.BEGIN_RAINING, 0f));
            assertFalse(d.held());
            assertTrue(indexOf(d.victim(), EntityVelocityPacket.class) < indexOf(d.victim(), ChangeGameStatePacket.class));
        } finally {
            d.remove();
        }
    }

    @Test
    void anythingSentWaits() throws InterruptedException {
        Duo d = hit(PacketDelay.NEXT_PACKET, "Any");
        try {
            d.victim().player.sendPacket(new SoundEffectPacket(SoundEvent.BLOCK_NOTE_BLOCK_BELL, Sound.Source.BLOCK, new Vec(0, 64, 0), 1f, 1f, 0));
            assertTrue(d.victim().sent(SoundEffectPacket.class).isEmpty(), "held behind the hit");
            d.victim().player.addPacketToQueue(new ClientPlayerPositionStatusPacket(true, false));
            List<SoundEffectPacket> sounds = d.victim().sent(SoundEffectPacket.class);
            assertEquals(SoundEvent.BLOCK_NOTE_BLOCK_BELL, sounds.getLast().soundEvent(), "and after it");
        } finally {
            d.remove();
        }
    }

    @Test
    void offTheHitLandsAtOnce() throws InterruptedException {
        Duo d = hit(null, "Now");
        try {
            assertEquals(1, d.victim().sent(EntityVelocityPacket.class).size());
            assertFalse(d.attacker().sent(SoundEffectPacket.class).isEmpty());
        } finally {
            d.remove();
        }
    }

    @Test
    void aTypeOptsOut() throws InterruptedException {
        DamageConfig base = Vanilla18.damage();
        DamageConfig damage = DamageConfig.builder(base).hitHold(PacketDelay.NEXT_PACKET)
                .typeConfig(((MeleeDamageConfig) base.typeConfig(MeleeDamage.KEY)).toBuilder().held(false).build())
                .build();
        Duo d = hit(damage, false, Before.HEARD, "Type");
        try {
            assertFalse(d.held());
        } finally {
            d.remove();
        }
    }

    @Test
    void aSourceOptsOut() throws InterruptedException {
        DamageConfig base = Vanilla18.damage();
        DamageConfig damage = DamageConfig.builder(base).hitHold(PacketDelay.NEXT_PACKET)
                .typeConfig(((MeleeDamageConfig) base.typeConfig(MeleeDamage.KEY)).toBuilder()
                        .held(ctx -> !(ctx.snap().source() instanceof Player p && p.getUsername().equals("HaSrc")))
                        .build())
                .build();
        Duo d = hit(damage, false, Before.HEARD, "Src");
        try {
            assertFalse(d.held());
        } finally {
            d.remove();
        }
    }

    @Test
    void otherDamageWaits() {
        Instance inst = flatInstance(MechanicsProfile.builder().set(MechanicsKeys.DAMAGE,
                DamageConfig.builder(Vanilla18.damage()).hitHold(PacketDelay.NEXT_PACKET).build()).build());
        FakePlayer victim = FakePlayer.connect(inst, new Pos(8.5, 64, 8.5), "HvGen");
        try {
            victim.player.setHealth(20f);
            victim.player.addPacketToQueue(new ClientPunchPacket());
            victim.sent.clear();
            services.damage().apply(DamageSnapshot.of(victim.player, GenericDamage.INSTANCE).withAmount(2f));
            assertTrue(victim.sent(UpdateHealthPacket.class).isEmpty(), "held");
            victim.player.addPacketToQueue(new ClientPlayerPositionStatusPacket(true, false));
            assertFalse(victim.sent(UpdateHealthPacket.class).isEmpty(), "out with the move");
        } finally {
            victim.player.remove();
        }
    }

    @Test
    void theBlastGoesFirst() {
        Instance inst = flatInstance(MechanicsProfile.builder()
                .set(MechanicsKeys.DAMAGE, DamageConfig.builder(Vanilla18.damage()).hitHold(PacketDelay.NEXT_PACKET).build())
                .set(MechanicsKeys.EXPLOSION, Explosion.config())
                .build());
        FakePlayer victim = FakePlayer.connect(inst, new Pos(8.5, 64, 8.5), "HvBlast");
        try {
            victim.player.setHealth(20f);
            victim.player.addPacketToQueue(new ClientPunchPacket());
            victim.sent.clear();
            new ExplosionSystem(polyp, null).explode(inst, new Pos(10.5, 64.5, 8.5), 2.0f, null);
            assertEquals(1, victim.sent(ExplosionPacket.class).size(), "the blast at once");
            assertTrue(victim.sent(EntityVelocityPacket.class).isEmpty(), "its push waits");
            assertTrue(victim.sent(UpdateHealthPacket.class).isEmpty(), "and its damage");
            victim.player.addPacketToQueue(new ClientPlayerPositionStatusPacket(true, false));
            assertEquals(1, victim.sent(EntityVelocityPacket.class).size(), "out with the move");
            assertFalse(victim.sent(UpdateHealthPacket.class).isEmpty());
        } finally {
            victim.player.remove();
        }
    }

    /** A timer thread lets it go, as late as a busy machine wakes it. */
    private static boolean timesOut(FakePlayer p, Class<? extends ServerPacket> held) {
        long start = System.nanoTime();
        // no sleep: Windows rounds short sleeps to 15.6 ms
        while (p.sent(held).isEmpty() && System.nanoTime() - start < 500_000_000L) Thread.onSpinWait();
        return !p.sent(held).isEmpty();
    }

    private static int indexOf(FakePlayer p, Class<?> type) {
        List<SendablePacket> sent = p.sent;
        for (int i = 0; i < sent.size(); i++) {
            Object packet = SendablePacket.extractServerPacket(ConnectionState.PLAY, sent.get(i));
            if (type.isInstance(packet)) return i;
        }
        return -1;
    }
}
