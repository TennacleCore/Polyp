package io.github.term4.polyp.mechanics.attribute.catalog.effect;

import io.github.term4.polyp.Services;
import io.github.term4.polyp.mechanics.attribute.source.Behavior;
import io.github.term4.polyp.mechanics.attribute.source.EntitySource;
import io.github.term4.polyp.mechanics.attribute.source.Source;
import io.github.term4.polyp.mechanics.explosion.Blast;
import io.github.term4.polyp.mechanics.explosion.ExplosionSystem;
import io.github.term4.polyp.world.MechanicsWorld;
import net.kyori.adventure.key.Key;
import net.minestom.server.entity.LivingEntity;
import net.minestom.server.particle.Particle;
import net.minestom.server.sound.SoundEvent;

import java.util.concurrent.ThreadLocalRandom;

/** Wind Charged (26) - a 3 to 5 power wind burst at the death's mid-height. */
public final class WindCharged {

    public static final Key KEY = Key.key("minecraft:wind_charged");

    /** The wind charge's calculator; its cause is the body, not a wind charge, so the fall is not softened. */
    public static final Blast BURST = new Blast(false, false, 1.22, false, false,
            Particle.GUST_EMITTER_LARGE, SoundEvent.ENTITY_BREEZE_WIND_BURST);

    private WindCharged() {}

    private static final Behavior BURST_ON_DEATH = new Behavior() {
        @Override public void onDeath(Services services, LivingEntity entity, int level) {
            ExplosionSystem explosion = services.explosion();
            if (explosion == null || entity.getInstance() == null) return;
            float power = 3f + ThreadLocalRandom.current().nextFloat() * 2f;
            var center = entity.getPosition().add(0, entity.getBoundingBox().height() / 2.0, 0);
            explosion.explode(MechanicsWorld.of(entity), center, power, entity, null, BURST);
        }
    };

    public static final Source MODERN = new EntitySource(KEY) {
        @Override public Behavior behavior() { return BURST_ON_DEATH; }
    };
}
