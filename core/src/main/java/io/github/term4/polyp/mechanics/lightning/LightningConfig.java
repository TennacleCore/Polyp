package io.github.term4.polyp.mechanics.lightning;

import io.github.term4.polyp.codegen.GenerateBuilder;
import io.github.term4.polyp.config.FieldValue;
import io.github.term4.polyp.config.SubjectContext;
import net.minestom.server.entity.Entity;
import org.jetbrains.annotations.Nullable;

/**
 * Per-scope lightning, via the {@code lightning} profile member, resolved from the world a bolt strikes. Unset knobs
 * resolve vanilla, the same in both eras. A bolt hits whatever touches a {@code height}-tall column grown by
 * {@code reach}, on each of its two live ticks and again per flash.
 */
@GenerateBuilder
public final class LightningConfig {

    /** {@code target} is null for the bolt-wide knobs. */
    public record LightningContext(LightningBolt bolt, @Nullable Entity target) implements SubjectContext {
        @Override public @Nullable Entity subject() { return target != null ? target : bolt.cause(); }
    }

    /** Unset = on; off, nothing calls a bolt down. */
    public final @Nullable FieldValue<LightningContext, Boolean> enabled;
    public final @Nullable FieldValue<LightningContext, Float> damage;
    /** Burn for a body not already burning; a burning one gets one more tick. 0 sets nothing alight. Unset = 160. */
    public final @Nullable FieldValue<LightningContext, Integer> fireTicks;
    public final @Nullable FieldValue<LightningContext, Double> reach;
    public final @Nullable FieldValue<LightningContext, Double> height;
    /** Fire blocks at the strike point. Unset = on. */
    public final @Nullable FieldValue<LightningContext, Boolean> fire;
    /** Fires tried in the 3x3x3 around the strike point on its first tick. Unset = 4. */
    public final @Nullable FieldValue<LightningContext, Integer> extraFires;
    /** Re-strikes after the first, each two more ticks of hits and a fire. Unset = 1 to 3. */
    public final @Nullable FieldValue<LightningContext, Integer> flashes;
    public final @Nullable FieldValue<LightningContext, LightningBehavior> behavior;

    private LightningConfig(Builder b) {
        this.enabled = b.enabled;
        this.damage = b.damage;
        this.fireTicks = b.fireTicks;
        this.reach = b.reach;
        this.height = b.height;
        this.fire = b.fire;
        this.extraFires = b.extraFires;
        this.flashes = b.flashes;
        this.behavior = b.behavior;
    }

    public LightningConfig fromBase(LightningConfig base) {
        Builder b = new Builder();
        b.mergeKnobs(this, base);
        return b.build();
    }

    public Builder toBuilder() { return new Builder(this); }
    public static Builder builder() { return new Builder(); }
    public static Builder builder(@Nullable LightningConfig base) { return base != null ? new Builder(base) : new Builder(); }

    public static final class Builder extends LightningConfigBuilderBase<Builder> {
        @Override protected Builder self() { return this; }
        Builder() {}
        Builder(LightningConfig c) { super(c); }
        public LightningConfig build() { return new LightningConfig(this); }
    }
}
