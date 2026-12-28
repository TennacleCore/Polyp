package io.github.term4.polyp.platform.player;

import io.github.term4.polyp.MechanicsKeys;
import io.github.term4.polyp.MechanicsProfile;
import io.github.term4.polyp.config.KeySet;
import io.github.term4.polyp.config.PathEdits;
import io.github.term4.polyp.mechanics.attack.AttackSnapshot;
import io.github.term4.polyp.mechanics.attack.AttackSystem;
import io.github.term4.polyp.mechanics.damage.DamageConfig;
import io.github.term4.polyp.presets.vanilla18.Vanilla18;
import io.github.term4.polyp.testsupport.FakePlayer;
import io.github.term4.polyp.testsupport.HeadlessServerTest;
import net.kyori.adventure.text.Component;
import net.minestom.server.MinecraftServer;
import net.minestom.server.coordinate.Pos;
import net.minestom.server.coordinate.Vec;
import net.minestom.server.entity.GameMode;
import net.minestom.server.instance.Instance;
import net.minestom.server.listener.common.KeepAliveListener;
import net.minestom.server.network.ConnectionState;
import net.minestom.server.network.packet.client.common.ClientKeepAlivePacket;
import net.minestom.server.network.packet.client.play.ClientPunchPacket;
import net.minestom.server.network.packet.server.SendablePacket;
import net.minestom.server.network.packet.server.play.DamageEventPacket;
import net.minestom.server.network.packet.server.play.EntityPositionPacket;
import net.minestom.server.network.packet.server.play.EntityVelocityPacket;
import net.minestom.server.network.packet.server.play.PlayerInfoUpdatePacket;
import net.minestom.server.network.packet.server.play.RespawnPacket;
import net.minestom.server.network.packet.server.play.SetTimePacket;
import net.minestom.server.network.packet.server.play.SoundEffectPacket;
import net.minestom.server.network.packet.server.play.SystemChatPacket;
import net.minestom.server.network.packet.server.play.UpdateHealthPacket;
import net.minestom.server.network.packet.server.play.data.VecDelta;
import org.jetbrains.annotations.Nullable;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import java.util.List;
import java.util.Map;

class PacketDelayTest extends HeadlessServerTest {

    private static final int LONG = 2_000; // no timeout inside a test

    @BeforeAll
    static void installAttack() {
        AttackSystem.install(polyp);
    }

    private static Instance world(@Nullable PacketDelay stream, @Nullable PacketDelay hits) {
        return flatInstance(MechanicsProfile.builder()
                .set(MechanicsKeys.ATTACK, Vanilla18.attack())
                .set(MechanicsKeys.DAMAGE, DamageConfig.builder(Vanilla18.damage()).hitHold(hits).build())
                .set(MechanicsKeys.PLAYER, PlayerConfig.builder().packetDelay(stream).build()).build());
    }

    private static FakePlayer join(@Nullable PacketDelay stream, String name) {
        FakePlayer p = FakePlayer.connect(world(stream, null), new Pos(8.5, 64, 8.5), name);
        speak(p);
        speak(p); // the first lets out what waited and leaves it in flight
        p.sent.clear();
        return p;
    }

    private static void speak(FakePlayer p) {
        p.player.addPacketToQueue(new ClientPunchPacket());
    }

    private static void health(FakePlayer p, float health) {
        p.player.sendPacket(new UpdateHealthPacket(health, 20, 5f));
    }

    private static void chat(FakePlayer p, int bytes) {
        p.player.sendPacket(new SystemChatPacket(Component.text("x".repeat(bytes)), false));
    }

    private static void velocity(FakePlayer p) {
        p.player.sendPacket(new EntityVelocityPacket(p.player.getEntityId(), new Vec(1, 0, 0)));
    }

    private static int healths(FakePlayer p) {
        return p.sent(UpdateHealthPacket.class).size();
    }

    @Test
    void nagleHoldsTheSecond() {
        FakePlayer p = join(PacketDelay.NAGLE.timeout(LONG), "PdSecond");
        try {
            health(p, 20f);
            assertEquals(1, healths(p), "nothing ahead of it");
            health(p, 19f);
            health(p, 18f);
            assertEquals(1, healths(p));
            speak(p);
            assertEquals(3, healths(p));
            assertEquals(18f, p.sent(UpdateHealthPacket.class).getLast().health(), "in order");
            health(p, 17f);
            assertEquals(3, healths(p), "what was let out is in flight itself");
        } finally {
            p.player.remove();
        }
    }

    @Test
    void nextPacketHoldsTheFirst() {
        FakePlayer p = join(PacketDelay.NEXT_PACKET.timeout(LONG), "PdFirst");
        try {
            health(p, 20f);
            assertEquals(0, healths(p));
            speak(p);
            assertEquals(1, healths(p));
        } finally {
            p.player.remove();
        }
    }

    @Test
    void aTimeoutEndsTheWaiting() {
        FakePlayer p = join(PacketDelay.NAGLE, "PdTimeout");
        try {
            health(p, 20f);
            long start = System.nanoTime();
            health(p, 19f);
            while (healths(p) < 2 && System.nanoTime() - start < 500_000_000L) Thread.onSpinWait();
            assertTrue(System.nanoTime() - start > 35_000_000L, "not before 40 ms");
            assertEquals(2, healths(p));
            health(p, 18f);
            health(p, 17f);
            assertEquals(4, healths(p), "acknowledged at once while the player is quiet");
            speak(p);
            health(p, 16f);
            health(p, 15f);
            assertEquals(5, healths(p), "and waiting again once heard");
        } finally {
            p.player.remove();
        }
    }

    @Test
    void theListedOvertake() {
        FakePlayer p = join(PacketDelay.NEXT_PACKET.timeout(LONG).except(UpdateHealthPacket.class), "PdExcept");
        try {
            velocity(p);
            health(p, 20f);
            assertEquals(1, healths(p));
            assertTrue(p.sent(EntityVelocityPacket.class).isEmpty());
        } finally {
            p.player.remove();
        }
    }

    @Test
    void onlyTheListedWait() {
        FakePlayer p = join(PacketDelay.NEXT_PACKET.timeout(LONG).only(EntityVelocityPacket.class), "PdOnly");
        try {
            velocity(p);
            health(p, 20f);
            assertEquals(1, healths(p));
            assertTrue(p.sent(EntityVelocityPacket.class).isEmpty());
            speak(p);
            assertEquals(1, p.sent(EntityVelocityPacket.class).size());
        } finally {
            p.player.remove();
        }
    }

    @Test
    void otherPlayersMovesWait() {
        Instance inst = world(PacketDelay.NEXT_PACKET.timeout(LONG), null);
        FakePlayer p = FakePlayer.connect(inst, new Pos(8.5, 64, 8.5), "PdWatch");
        FakePlayer mover = FakePlayer.connect(inst, new Pos(10.5, 64, 8.5), "PdMove");
        try {
            inst.tick(System.currentTimeMillis());
            speak(p);
            p.sent.clear();
            assertFalse(mover.player.hasPredictableViewers(), "kept off Minestom's batch");
            mover.player.sendPacketToViewers(new EntityPositionPacket(mover.player.getEntityId(), new VecDelta.Linear((short) 1, (short) 0, (short) 0), true));
            assertTrue(p.sent(EntityPositionPacket.class).isEmpty());
            speak(p);
            assertEquals(1, p.sent(EntityPositionPacket.class).size());
        } finally {
            p.player.remove();
            mover.player.remove();
        }
    }

    @Test
    void offNothingWaits() {
        FakePlayer p = join(null, "PdOff");
        try {
            health(p, 20f);
            health(p, 19f);
            assertEquals(2, healths(p));
            assertTrue(p.player.hasPredictableViewers());
        } finally {
            p.player.remove();
        }
    }

    @Test
    void switchingOffLetsItOut() {
        FakePlayer p = join(PacketDelay.NEXT_PACKET.timeout(LONG), "PdSwitch");
        try {
            health(p, 20f);
            ((PolypPlayer) p.player).packetDelay(null);
            assertEquals(1, healths(p));
            health(p, 19f);
            assertEquals(2, healths(p));
        } finally {
            p.player.remove();
        }
    }

    @Test
    void nagleHitsFollowWhatIsInFlight() {
        Instance inst = world(null, PacketDelay.NAGLE.timeout(LONG));
        FakePlayer attacker = FakePlayer.connect(inst, new Pos(8.5, 64, 8.5, 0f, 0f), "PdHitA");
        FakePlayer victim = FakePlayer.connect(inst, new Pos(8.5, 64, 10.5), "PdHitV");
        try {
            victim.player.setHealth(20f);
            // a first attack also sends the attacker their attributes
            FakePlayer first = FakePlayer.connect(inst, new Pos(9.5, 64, 10.5), "PdHitF");
            polyp.module(AttackSystem.class).apply(new AttackSnapshot(attacker.player, first.player, null));
            first.player.remove();
            speak(attacker);
            speak(attacker);
            attacker.sent.clear();
            victim.sent.clear();
            polyp.module(AttackSystem.class).apply(new AttackSnapshot(attacker.player, victim.player, null));
            assertEquals(1, attacker.sent(DamageEventPacket.class).size(), "first out: the flash");
            assertTrue(attacker.sent(SoundEffectPacket.class).isEmpty(), "the sound behind it");
            assertTrue(victim.sent(UpdateHealthPacket.class).isEmpty());
            speak(attacker);
            assertFalse(attacker.sent(SoundEffectPacket.class).isEmpty());
            speak(victim);
            assertFalse(victim.sent(UpdateHealthPacket.class).isEmpty());
        } finally {
            attacker.player.remove();
            victim.player.remove();
        }
    }

    /** An attack is drained before the victim's own tick of the same server tick. */
    @Test
    void aHoldOutlastsItsTick() {
        FakePlayer p = join(PacketDelay.NEXT_PACKET, "PdTick");
        try {
            MinecraftServer.getSchedulerManager().scheduleNextTick(() -> health(p, 20f));
            long start = System.nanoTime();
            MinecraftServer.getSchedulerManager().processTick();
            p.player.update(System.currentTimeMillis());
            p.player.scheduler().processTick();
            boolean held = healths(p) == 0;
            if (System.nanoTime() - start < 30_000_000L) assertTrue(held, "still waiting when its tick is over");
        } finally {
            p.player.remove();
        }
    }

    @Test
    void theNextTickEndsTheWaiting() {
        for (PacketDelay delay : new PacketDelay[]{PacketDelay.NEXT_PACKET.nextTick(), PacketDelay.NAGLE.nextTick()}) {
            FakePlayer p = join(delay, "PdNext" + delay.rule().ordinal());
            try {
                MinecraftServer.getSchedulerManager().processTick();
                velocity(p); // NAGLE: in flight
                health(p, 20f);
                p.player.update(System.currentTimeMillis());
                p.player.scheduler().processTick();
                assertEquals(0, healths(p), delay.rule() + " outlasts its own tick");
                MinecraftServer.getSchedulerManager().processTick();
                assertEquals(1, healths(p), delay.rule() + " ends at the next one's start");
            } finally {
                p.player.remove();
            }
        }
    }

    @Test
    void holdingNothingIsNoDelay() {
        FakePlayer p = join(PacketDelay.NAGLE.only(), "PdNone");
        try {
            assertNull(((PolypPlayer) p.player).packetDelay());
        } finally {
            p.player.remove();
        }
    }

    @Test
    void aTimeoutIsOnTime() throws InterruptedException {
        FakePlayer p = join(PacketDelay.NEXT_PACKET, "PdExact");
        try {
            long sent = System.nanoTime();
            health(p, 20f);
            while (healths(p) == 0 && System.nanoTime() - sent < 1_000_000_000L) Thread.onSpinWait();
            long waited = System.nanoTime() - sent;
            assertTrue(waited >= 40_000_000L && waited < 100_000_000L, "40 ms, not " + waited / 1e6);
        } finally {
            p.player.remove();
        }
    }

    @Test
    void aFullSegmentSendsTheLine() {
        FakePlayer p = join(PacketDelay.NAGLE.timeout(LONG), "PdFull");
        try {
            velocity(p); // in flight
            for (int i = 0; i < 20; i++) health(p, 20f);
            assertEquals(0, healths(p));
            chat(p, 1000);
            assertEquals(0, healths(p), "under a segment: still waiting");
            chat(p, 300);
            assertEquals(20, healths(p));
            assertEquals(2, p.sent(SystemChatPacket.class).size(), "the whole line, its end too");
            health(p, 20f);
            assertEquals(20, healths(p), "its end is in flight");
        } finally {
            p.player.remove();
        }
    }

    @Test
    void aKeepAliveAnswerReleases() {
        FakePlayer p = join(PacketDelay.NAGLE.timeout(LONG), "PdAlive");
        try {
            velocity(p); // in flight
            health(p, 20f);
            assertEquals(0, healths(p));
            KeepAliveListener.listener(new ClientKeepAlivePacket(p.player.getLastKeepAlive()), p.player);
            assertEquals(1, healths(p));
        } finally {
            p.player.remove();
        }
    }

    @Test
    void aDirectSendKeepsItsPlace() {
        FakePlayer p = join(PacketDelay.NEXT_PACKET.timeout(LONG), "PdDirect");
        try {
            health(p, 20f);
            p.player.sendPackets(new SetTimePacket(1, Map.of()));
            assertEquals(1, healths(p), "what waited went first");
            assertTrue(p.sent.getLast() instanceof SetTimePacket);
        } finally {
            p.player.remove();
        }
    }

    @Test
    void aNewSkinFollowsItsTabEntry() {
        Instance inst = world(PacketDelay.NEXT_PACKET.timeout(LONG), null);
        FakePlayer viewer = FakePlayer.connect(inst, new Pos(8.5, 64, 8.5), "PdSkinV");
        FakePlayer other = FakePlayer.connect(inst, new Pos(8.5, 64, 10.5), "PdSkinO");
        try {
            speak(viewer);
            viewer.sent.clear();
            // Player.setSkin's tail, without its blocking teleport
            viewer.player.sendPacket(new PlayerInfoUpdatePacket(PlayerInfoUpdatePacket.Action.ADD_PLAYER,
                    new PlayerInfoUpdatePacket.Entry(other.player.getUuid(), "PdSkinO", List.of(), true, 0,
                            GameMode.SURVIVAL, null, null, 0, true)));
            ((PolypPlayer) other.player).showPlayer(viewer.player.getPlayerConnection());
            assertFalse(viewer.sent(PlayerInfoUpdatePacket.class).isEmpty());
            assertTrue(SendablePacket.extractServerPacket(ConnectionState.PLAY, viewer.sent.getFirst()) instanceof PlayerInfoUpdatePacket,
                    "the entry before the body");
        } finally {
            viewer.player.remove();
            other.player.remove();
        }
    }

    @Test
    void namesAreTheClasses() {
        assertEquals("minecraft:entity_velocity", PacketDelay.key(EntityVelocityPacket.class).asString());
        assertEquals("minecraft:respawn", PacketDelay.key(RespawnPacket.class).asString());
        assertEquals("minecraft:set_time", PacketDelay.key(SetTimePacket.class).asString());
    }

    @Test
    void dataSetsIt() {
        MechanicsProfile.Builder b = MechanicsProfile.builder();
        PathEdits.apply(b, null, "player/packetDelay", "nagle");
        assertEquals(PacketDelay.NAGLE, delay(b));
        PathEdits.apply(b, null, "player/packetDelay", "except(update_health, entity_velocity)");
        PathEdits.apply(b, null, "player/packetDelay", "timeout(60)");
        assertEquals(PacketDelay.NAGLE.except(UpdateHealthPacket.class, EntityVelocityPacket.class).timeout(60), delay(b));
        PathEdits.apply(b, null, "player/packetDelay", "next_tick()");
        assertEquals(PacketDelay.NAGLE.except(UpdateHealthPacket.class, EntityVelocityPacket.class).nextTick(), delay(b));
        PathEdits.apply(b, null, "player/packetDelay", "next_packet");
        assertEquals(KeySet.ALL, delay(b).packets(), "naming a rule starts over");
    }

    private static PacketDelay delay(MechanicsProfile.Builder b) {
        return b.build().get(MechanicsKeys.PLAYER).packetDelay.constantOrNull();
    }
}
