package io.github.term4.polyp.mechanics.attribute.catalog.effect;

import io.github.term4.polyp.mechanics.attribute.source.Behavior;
import io.github.term4.polyp.mechanics.attribute.source.EntitySource;
import io.github.term4.polyp.mechanics.attribute.source.Source;
import net.kyori.adventure.key.Key;
import net.minestom.server.entity.Entity;
import net.minestom.server.tag.Tag;

/** Glowing (26) - the outline flag while the effect lasts. */
public final class Glowing {

    public static final Key KEY = Key.key("minecraft:glowing");
    private static final Tag<Boolean> LIT = Tag.Transient("polyp:glowing-effect");

    private Glowing() {}

    // a glow the app set stays when the effect ends
    private static final Behavior OUTLINE = new Behavior() {
        @Override public void onApply(Entity entity, int level) {
            if (entity.isGlowing()) return;
            entity.setGlowing(true);
            entity.setTag(LIT, true);
        }
        @Override public void onRemove(Entity entity, int level) {
            if (entity.getTag(LIT) == null) return;
            entity.removeTag(LIT);
            entity.setGlowing(false);
        }
    };

    public static final Source MODERN = new EntitySource(KEY) {
        @Override public Behavior behavior() { return OUTLINE; }
    };
}
