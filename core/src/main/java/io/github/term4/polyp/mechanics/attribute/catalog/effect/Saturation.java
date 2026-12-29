package io.github.term4.polyp.mechanics.attribute.catalog.effect;

import io.github.term4.polyp.Services;
import io.github.term4.polyp.mechanics.attribute.source.Behavior;
import io.github.term4.polyp.mechanics.attribute.source.EntitySource;
import io.github.term4.polyp.mechanics.attribute.source.Source;
import io.github.term4.polyp.mechanics.hunger.HungerSystem;
import net.kyori.adventure.key.Key;
import net.minestom.server.entity.Entity;
import net.minestom.server.entity.Player;

/** Saturation (26) - every tick, {@code eat(level, 1.0)}: level food and {@code 2 × level} saturation. 1.8 never ticks it. */
public final class Saturation {

    public static final Key KEY = Key.key("minecraft:saturation");

    private Saturation() {}

    private static final Behavior FEED = new Behavior() {
        @Override public int tickInterval(int level) { return 1; }

        @Override public void onTick(Services services, Entity entity, int level) {
            HungerSystem hunger = services.hunger();
            if (hunger != null && entity instanceof Player p) hunger.restore(p, level, 2f * level);
        }
    };

    public static final Source MODERN = new EntitySource(KEY) {
        @Override public Behavior behavior() { return FEED; }
    };
}
