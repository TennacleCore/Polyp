package io.github.term4.polyp.mechanics.damage;

import io.github.term4.polyp.mechanics.damage.types.magic.MagicDamage;
import io.github.term4.polyp.presets.vanilla.Vanilla;
import io.github.term4.polyp.presets.vanilla18.Vanilla18;
import io.github.term4.polyp.testsupport.FakePlayer;
import io.github.term4.polyp.testsupport.HeadlessServerTest;
import io.github.term4.polyp.tracking.ClientVersion;
import net.minestom.server.coordinate.Pos;
import net.minestom.server.entity.damage.DamageType;
import net.minestom.server.network.packet.server.play.EntityVelocityPacket;
import net.minestom.server.network.packet.server.play.HitAnimationPacket;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ModernHurtTest extends HeadlessServerTest {

    private static FakePlayer victim(String name, boolean modern, int protocol) {
        FakePlayer p = FakePlayer.connect(flatInstance(modern ? Vanilla.profile() : Vanilla18.profile()), new Pos(8.5, 64, 8.5), name);
        polyp.clientInfo().setProtocol(p.player, protocol);
        p.sent.clear();
        return p;
    }

    private static void hit(FakePlayer p) {
        services.damage().apply(DamageSnapshot.of(p.player, MagicDamage.INSTANCE).withVanillaType(DamageType.INDIRECT_MAGIC).withAmount(2f).withPoint(new Pos(8.5, 64, 9.5)));
    }

    @Test
    void tiltIsModernOnly() {
        int protocol = ClientVersion.HURT_TILT_PROTOCOL;
        FakePlayer modern = victim("TiltModern", true, protocol);
        hit(modern);
        HitAnimationPacket tilt = modern.sent(HitAnimationPacket.class).getFirst();
        assertEquals(90f, tilt.yaw(), 1e-3, "from +z, facing it");
        FakePlayer old = victim("TiltOld", true, protocol - 1);
        hit(old);
        assertTrue(old.sent(HitAnimationPacket.class).isEmpty());
        FakePlayer legacy = victim("TiltLegacy", false, protocol);
        hit(legacy);
        assertTrue(legacy.sent(HitAnimationPacket.class).isEmpty());
    }

    @Test
    void splashHarmPushes() {
        FakePlayer p = victim("SplashPushed", true, ClientVersion.HURT_TILT_PROTOCOL);
        hit(p);
        for (int i = 0; i < 2; i++) p.player.getInstance().tick(System.currentTimeMillis()); // the tracker, a tick later
        var push = p.sent(EntityVelocityPacket.class).getLast().velocity();
        assertEquals(-0.4 * 0.91, push.z(), 1e-3, "0.4 away from the potion, one air tick on");
    }
}
