package io.github.term4.polyp.mechanics.attribute.catalog.effect;

import io.github.term4.polyp.Services;
import io.github.term4.polyp.api.event.mobs.EffectSpawnEvent;
import io.github.term4.polyp.fx.Fx;
import io.github.term4.polyp.fx.FxContext;
import io.github.term4.polyp.mechanics.attribute.source.Behavior;
import io.github.term4.polyp.mechanics.attribute.source.EntitySource;
import io.github.term4.polyp.mechanics.attribute.source.Source;
import io.github.term4.polyp.mechanics.damage.DamageSnapshot;
import io.github.term4.polyp.mechanics.mobs.MobsSystem;
import io.github.term4.polyp.mechanics.mobs.kinds.SilverfishEntity;
import io.github.term4.polyp.world.MechanicsWorld;
import net.kyori.adventure.key.Key;
import net.minestom.server.coordinate.Pos;
import net.minestom.server.coordinate.Vec;
import net.minestom.server.entity.EntityType;
import net.minestom.server.entity.LivingEntity;
import net.minestom.server.event.EventDispatcher;
import net.minestom.server.property.ServerProperties;

import java.util.concurrent.ThreadLocalRandom;

/** Infested (26) - a hurt body sheds 1-2 silverfish one time in ten. */
public final class Infested {

    public static final Key KEY = Key.key("minecraft:infested");

    private Infested() {}

    private static final Behavior SHED = new Behavior() {
        @Override public void onHurt(Services services, LivingEntity entity, int level, DamageSnapshot hit, float dealt) {
            if (entity.getInstance() == null) return;
            ThreadLocalRandom random = ThreadLocalRandom.current();
            if (random.nextFloat() > 0.1f) return;
            int count = 1 + random.nextInt(2);
            for (int i = 0; i < count; i++) shed(services, entity, random);
        }
    };

    private static void shed(Services services, LivingEntity host, ThreadLocalRandom random) {
        MechanicsWorld world = MechanicsWorld.of(host);
        Pos at = host.getPosition();
        Pos spawn = new Pos(at.x(), at.y() + host.getBoundingBox().height() / 2.0, at.z(), random.nextFloat() * 360f, 0f);
        Vec look = at.direction().mul(0.3).mul(1, 1.5, 1);
        Vec velocity = look.rotateAroundY(random.nextDouble(-Math.PI / 2, Math.PI / 2));
        EffectSpawnEvent event = new EffectSpawnEvent(world, host, EntityType.SILVERFISH, spawn, velocity);
        EventDispatcher.call(event);
        if (event.isCancelled()) return;
        MobsSystem mobs = services.mobs();
        if (mobs == null) return;
        SilverfishEntity silverfish = SilverfishEntity.spawn(mobs, world, spawn);
        silverfish.setVelocity(velocity.mul(ServerProperties.SERVER_TICKS_PER_SECOND.get()));
        Fx.play(services, Fx.INFESTED_SPAWN, FxContext.of(silverfish));
    }

    public static final Source MODERN = new EntitySource(KEY) {
        @Override public Behavior behavior() { return SHED; }
    };
}
