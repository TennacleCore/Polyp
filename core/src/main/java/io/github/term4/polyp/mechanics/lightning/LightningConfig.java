package io.github.term4.polyp.mechanics.lightning;

import org.jetbrains.annotations.Nullable;

/**
 * A bolt's numbers. It hits whatever touches a {@code height}-tall column grown by {@code reach}, on each of
 * its two live ticks and again per flash.
 *
 * @param fireTicks burn for a body not already burning; a burning one gets one more tick
 * @param extraFires fires tried in the 3x3x3 around the strike point, on top of the one at it
 */
public record LightningConfig(float damage, int fireTicks, double reach, double height,
                              boolean fire, int extraFires, LightningBehavior behavior) {

    public Builder toBuilder() { return new Builder(this); }

    public static Builder builder() { return new Builder(null); }

    public static final class Builder {
        private float damage = 5.0f;
        private int fireTicks = 160, extraFires = 4;
        private double reach = 3.0, height = 6.0;
        private boolean fire = true;
        private LightningBehavior behavior = LightningBehavior.VANILLA;

        private Builder(@Nullable LightningConfig c) {
            if (c == null) return;
            damage = c.damage; fireTicks = c.fireTicks; reach = c.reach; height = c.height;
            fire = c.fire; extraFires = c.extraFires; behavior = c.behavior;
        }

        public Builder damage(float v) { damage = v; return this; }
        public Builder fireTicks(int v) { fireTicks = v; return this; }
        public Builder reach(double v) { reach = v; return this; }
        public Builder height(double v) { height = v; return this; }
        public Builder fire(boolean v) { fire = v; return this; }
        public Builder extraFires(int v) { extraFires = v; return this; }
        public Builder behavior(LightningBehavior v) { behavior = v; return this; }

        public LightningConfig build() {
            return new LightningConfig(damage, fireTicks, reach, height, fire, extraFires, behavior);
        }
    }
}
