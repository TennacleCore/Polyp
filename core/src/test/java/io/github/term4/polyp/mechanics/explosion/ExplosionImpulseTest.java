package io.github.term4.polyp.mechanics.explosion;

import io.github.term4.polyp.MechanicsKeys;
import io.github.term4.polyp.MechanicsProfile;
import io.github.term4.polyp.presets.vanilla18.Explosion;
import io.github.term4.polyp.testsupport.FakePlayer;
import io.github.term4.polyp.testsupport.HeadlessServerTest;
import net.minestom.server.coordinate.Pos;
import net.minestom.server.coordinate.Vec;
import net.minestom.server.instance.Instance;
import net.minestom.server.network.packet.server.play.EntityImpulsePacket;
import net.minestom.server.network.packet.server.play.EntityVelocityPacket;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** 26.4 moved the explosion's client-applied push into its own packet, still added to the client's motion. */
class ExplosionImpulseTest extends HeadlessServerTest {

    private static FakePlayer victim(String name) {
        Instance inst = flatInstance(MechanicsProfile.builder().set(MechanicsKeys.EXPLOSION, Explosion.config()).build());
        FakePlayer victim = FakePlayer.connect(inst, new Pos(8.5, 64, 8.5), name);
        victim.sent.clear();
        return victim;
    }

    @Test
    void pushIsAnImpulse() {
        FakePlayer victim = victim("EiPush");
        try {
            new ExplosionSystem(polyp, null).explode(victim.player.getInstance(), new Pos(10.5, 64.5, 8.5), 2.0f, null);
            EntityImpulsePacket push = victim.sent(EntityImpulsePacket.class).getFirst();
            assertEquals(victim.player.getEntityId(), push.entityId());
            assertTrue(push.impulse().x() < 0, "away from the blast");
            assertTrue(victim.sent(EntityVelocityPacket.class).isEmpty());
        } finally {
            victim.player.remove();
        }
    }

    @Test
    void uniformPushIsAnImpulse() {
        FakePlayer victim = victim("EiUniform");
        try {
            new ExplosionSystem(polyp, null).explodeUniform(victim.player.getInstance(), new Pos(10.5, 64.5, 8.5), 2.0f,
                    null, new Vec(0, 0.5, 0));
            EntityImpulsePacket push = victim.sent(EntityImpulsePacket.class).getFirst();
            assertEquals(0.5, push.impulse().y(), 1e-3);
            assertTrue(victim.sent(EntityVelocityPacket.class).isEmpty());
        } finally {
            victim.player.remove();
        }
    }
}
