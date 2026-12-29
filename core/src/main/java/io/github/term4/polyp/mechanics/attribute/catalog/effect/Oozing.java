package io.github.term4.polyp.mechanics.attribute.catalog.effect;

import io.github.term4.polyp.Services;
import io.github.term4.polyp.api.event.mobs.EffectSpawnEvent;
import io.github.term4.polyp.mechanics.attribute.source.Behavior;
import io.github.term4.polyp.mechanics.attribute.source.EntitySource;
import io.github.term4.polyp.mechanics.attribute.source.Source;
import io.github.term4.polyp.world.MechanicsWorld;
import net.kyori.adventure.key.Key;
import net.minestom.server.coordinate.Pos;
import net.minestom.server.coordinate.Vec;
import net.minestom.server.entity.Entity;
import net.minestom.server.entity.EntityType;
import net.minestom.server.entity.LivingEntity;
import net.minestom.server.event.EventDispatcher;

import java.util.concurrent.ThreadLocalRandom;

/**
 * Oozing (26) - two size-2 slimes at the death, fewer where slimes already crowd. Polyp has no slime: each goes out as
 * an {@link EffectSpawnEvent} for the app to spawn.
 */
public final class Oozing {

    public static final Key KEY = Key.key("minecraft:oozing");
    public static final int SLIME_SIZE = 2;
    private static final int COUNT = 2;
    private static final int MAX_CRAMMING = 24; // the maxEntityCramming gamerule's default

    private Oozing() {}

    private static final Behavior OOZE = new Behavior() {
        @Override public void onDeath(Services services, LivingEntity entity, int level) {
            if (entity.getInstance() == null) return;
            MechanicsWorld world = MechanicsWorld.of(entity);
            int spawns = Math.clamp(COUNT, 0, Math.max(0, MAX_CRAMMING - nearbySlimes(entity)));
            Pos at = entity.getPosition();
            for (int i = 0; i < spawns; i++) {
                Pos spawn = new Pos(at.x(), at.y() + 0.5, at.z(), ThreadLocalRandom.current().nextFloat() * 360f, 0f);
                EventDispatcher.call(new EffectSpawnEvent(world, entity, EntityType.SLIME, spawn, Vec.ZERO));
            }
        }
    };

    // NearbySlimes.closeTo: the body's box grown by 2
    private static int nearbySlimes(LivingEntity body) {
        var box = body.getBoundingBox().grow(2, 2, 2);
        Pos at = body.getPosition();
        int count = 0;
        for (Entity e : body.getInstance().getNearbyEntities(at, 2 + Math.max(box.width(), box.height()))) {
            if (e.getEntityType() == EntityType.SLIME && box.intersectEntity(at, e) && ++count >= MAX_CRAMMING) break;
        }
        return count;
    }

    public static final Source MODERN = new EntitySource(KEY) {
        @Override public Behavior behavior() { return OOZE; }
    };
}
