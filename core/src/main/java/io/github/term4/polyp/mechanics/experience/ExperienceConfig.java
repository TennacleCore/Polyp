package io.github.term4.polyp.mechanics.experience;

import io.github.term4.polyp.codegen.GenerateBuilder;
import io.github.term4.polyp.config.FieldValue;
import io.github.term4.polyp.config.SubjectContext;
import net.minestom.server.entity.Entity;
import org.jetbrains.annotations.Nullable;

/** Experience orb pickup, via the {@code experience} profile member; no config, no rules (Minestom's: the orb goes, nothing gained). */
@GenerateBuilder
public final class ExperienceConfig {

    /** @param level the subject's level at the time of asking */
    public record ExperienceContext(@Nullable Entity subject, int level) implements SubjectContext {}

    /** Ticks between two orb pickups; unset 2. */
    public final @Nullable FieldValue<ExperienceContext, Integer> pickupInterval;
    /** Unset true: what Mending leaves of an orb reaches the player. */
    public final @Nullable FieldValue<ExperienceContext, Boolean> gains;
    /** Points from {@code level} to the next; unset vanilla's (both eras). */
    public final @Nullable FieldValue<ExperienceContext, Integer> toNextLevel;

    private ExperienceConfig(Builder b) {
        this.pickupInterval = b.pickupInterval;
        this.gains = b.gains;
        this.toNextLevel = b.toNextLevel;
    }

    public ExperienceConfig fromBase(ExperienceConfig base) {
        Builder b = new Builder();
        b.mergeKnobs(this, base);
        return b.build();
    }

    public Builder toBuilder() { return new Builder(this); }
    public static Builder builder() { return new Builder(); }
    public static Builder builder(@Nullable ExperienceConfig base) { return base != null ? new Builder(base) : new Builder(); }

    public static final class Builder extends ExperienceConfigBuilderBase<Builder> {
        @Override protected Builder self() { return this; }
        Builder() {}
        Builder(ExperienceConfig c) { super(c); }
        public ExperienceConfig build() { return new ExperienceConfig(this); }
    }
}
