package io.github.term4.polyp.mechanics.projectile.entities;

import io.github.term4.polyp.mechanics.damage.types.fall.FallDamage;
import io.github.term4.polyp.mechanics.explosion.Blast;
import io.github.term4.polyp.mechanics.explosion.ExplosionSystem;
import io.github.term4.polyp.world.MechanicsWorld;
import io.github.term4.polyp.mechanics.projectile.ProjectileSnapshot;
import io.github.term4.polyp.mechanics.projectile.types.WindCharge;
import io.github.term4.polyp.presets.vanilla.Projectiles;
import io.github.term4.polyp.presets.vanilla.Vanilla;
import io.github.term4.polyp.testsupport.FakePlayer;
import io.github.term4.polyp.testsupport.HeadlessServerTest;
import net.minestom.server.collision.Aerodynamics;
import net.minestom.server.coordinate.Pos;
import net.minestom.server.coordinate.Vec;
import net.minestom.server.entity.EntityType;
import net.minestom.server.instance.Instance;
import net.minestom.server.network.packet.server.play.EntityImpulsePacket;
import net.minestom.server.network.packet.server.play.ExplosionPacket;
import net.minestom.server.particle.Particle;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class WindChargeTest extends HeadlessServerTest {

    @BeforeAll
    static void mechanics() {
        ExplosionSystem.install(polyp);
    }

    @Test
    void burstPushesWithoutHurting() {
        Instance inst = flatInstance(Vanilla.profile());
        FakePlayer near = FakePlayer.connect(inst, new Pos(8.5, 64, 9.3), "WcNear");
        ProjectileSnapshot snap = new ProjectileSnapshot(null, WindCharge.INSTANCE, null, 1.0, null, null, null, null);
        WindChargeEntity charge = new WindChargeEntity(null, EntityType.WIND_CHARGE, snap, Projectiles.windCharge());
        charge.setAerodynamics(new Aerodynamics(0.0, 1.0, 1.0));
        charge.setInstance(inst, new Pos(8.5, 66, 8.5)).join();
        charge.setVelocityBt(new Vec(0, -1.5, 0));
        for (int i = 0; i < 5 && !charge.isRemoved(); i++) charge.tick(i);
        assertTrue(charge.isRemoved());
        ExplosionPacket burst = near.sent(ExplosionPacket.class).getFirst();
        assertEquals(Particle.GUST_EMITTER_SMALL, burst.particle());
        assertFalse(near.sent(EntityImpulsePacket.class).isEmpty());
        assertEquals(20f, near.player.getHealth());
        assertNotNull(FallDamage.impulseImpactY(near.player));
        assertTrue(FallDamage.inImpulseGrace(near.player));
        // ServerPlayer.onExplosionHit: any other blast ends the grace, the impact height stays
        polyp.module(ExplosionSystem.class).explode(MechanicsWorld.of(near.player), new Pos(8.5, 64, 10.5), 1f, null, null, Blast.PLAIN);
        assertFalse(FallDamage.inImpulseGrace(near.player));
        assertNotNull(FallDamage.impulseImpactY(near.player));
    }

    @Test
    void burstRedirectsCharges() {
        Instance inst = flatInstance(Vanilla.profile());
        FakePlayer first = FakePlayer.connect(inst, new Pos(2.5, 64, 2.5), "WcFirst");
        FakePlayer second = FakePlayer.connect(inst, new Pos(14.5, 64, 14.5), "WcSecond");
        WindChargeEntity drifting = charge(first, inst, new Pos(9.5, 65, 8.5));
        drifting.setVelocityBt(Vec.ZERO);
        WindChargeEntity burst = charge(second, inst, new Pos(8.5, 66, 8.5));
        burst.setVelocityBt(new Vec(0, -1.5, 0));
        for (int i = 0; i < 5 && !burst.isRemoved(); i++) burst.tick(i);
        assertTrue(burst.isRemoved());
        assertEquals(second.player, drifting.getShooter(), "handed to the burst's owner");
        assertTrue(drifting.velocityBt().x() > 0, "pushed away");
    }

    private static WindChargeEntity charge(FakePlayer owner, Instance inst, Pos at) {
        ProjectileSnapshot snap = new ProjectileSnapshot(owner.player, WindCharge.INSTANCE, null, 1.0, null, null, null, null);
        WindChargeEntity charge = new WindChargeEntity(owner.player, EntityType.WIND_CHARGE, snap, Projectiles.windCharge());
        charge.setAerodynamics(new Aerodynamics(0.0, 1.0, 1.0));
        charge.setInstance(inst, at).join();
        return charge;
    }
}
