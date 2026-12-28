package io.github.term4.polyp.mechanics.projectile.cloud;

import org.jetbrains.annotations.Nullable;

/**
 * An effect cloud's numbers. Radius changes are per tick and per body affected; the cloud is gone below
 * {@code minRadius}, or {@code duration} ticks after its wait ({@code -1} = never).
 *
 * @param instantStrength what an instant effect (healing, harming) lands at
 */
public record CloudConfig(float radius, float radiusPerTick, float radiusOnUse, float minRadius, float maxRadius,
                          int duration, int durationOnUse, int waitTime, int reapplyDelay, int applyEvery,
                          double instantStrength, CloudBehavior behavior) {

    public Builder toBuilder() { return new Builder(this); }

    public static Builder builder() { return new Builder(null); }

    public static final class Builder {
        private float radius = 3.0f, radiusPerTick, radiusOnUse, minRadius = 0.5f, maxRadius = 32.0f;
        private int duration = -1, durationOnUse, waitTime = 20, reapplyDelay = 20, applyEvery = 5;
        private double instantStrength = 0.5;
        private CloudBehavior behavior = CloudBehavior.VANILLA;

        private Builder(@Nullable CloudConfig c) {
            if (c == null) return;
            radius = c.radius; radiusPerTick = c.radiusPerTick; radiusOnUse = c.radiusOnUse; minRadius = c.minRadius; maxRadius = c.maxRadius;
            duration = c.duration; durationOnUse = c.durationOnUse; waitTime = c.waitTime;
            reapplyDelay = c.reapplyDelay; applyEvery = c.applyEvery; instantStrength = c.instantStrength;
            behavior = c.behavior;
        }

        public Builder radius(float v) { radius = v; return this; }
        public Builder radiusPerTick(float v) { radiusPerTick = v; return this; }
        public Builder radiusOnUse(float v) { radiusOnUse = v; return this; }
        public Builder minRadius(float v) { minRadius = v; return this; }
        public Builder maxRadius(float v) { maxRadius = v; return this; }
        public Builder duration(int v) { duration = v; return this; }
        public Builder durationOnUse(int v) { durationOnUse = v; return this; }
        public Builder waitTime(int v) { waitTime = v; return this; }
        public Builder reapplyDelay(int v) { reapplyDelay = v; return this; }
        public Builder applyEvery(int v) { applyEvery = v; return this; }
        public Builder instantStrength(double v) { instantStrength = v; return this; }
        public Builder behavior(CloudBehavior v) { behavior = v; return this; }

        public CloudConfig build() {
            return new CloudConfig(radius, radiusPerTick, radiusOnUse, minRadius, maxRadius, duration, durationOnUse, waitTime,
                    reapplyDelay, applyEvery, instantStrength, behavior);
        }
    }
}
