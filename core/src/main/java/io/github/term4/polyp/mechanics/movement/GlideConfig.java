package io.github.term4.polyp.mechanics.movement;

import io.github.term4.polyp.codegen.GenerateBuilder;
import io.github.term4.polyp.config.FieldValue;
import io.github.term4.polyp.config.SubjectContext;
import net.minestom.server.entity.Entity;
import net.minestom.server.entity.EquipmentSlot;
import net.minestom.server.item.ItemStack;
import org.jetbrains.annotations.Nullable;

/** Elytra flight rules, via the {@code glide} profile member; no config, no rules. The motion is
 *  {@code VelocityConfig.glideModel}. */
@GenerateBuilder
public final class GlideConfig {

    /** @param speedLost horizontal speed a wall took this tick; 0 elsewhere */
    public record GlideContext(@Nullable Entity subject, ItemStack item, @Nullable EquipmentSlot slot, double speedLost)
            implements SubjectContext {
        public GlideContext(@Nullable Entity subject) { this(subject, ItemStack.AIR, null, 0); }
    }

    /** Unset, {@code canGlide}: airborne, not riding, no Levitation, a glider worn. */
    public final @Nullable FieldValue<GlideContext, Boolean> canGlide;
    /** Unset, a {@code glider} item in its own equippable slot that the next wear won't break. */
    public final @Nullable FieldValue<GlideContext, Boolean> glider;
    /** Unset false. */
    public final @Nullable FieldValue<GlideContext, Boolean> startsInLiquid;
    /** Ticks between wears; unset 20, 0 never. */
    public final @Nullable FieldValue<GlideContext, Integer> wearInterval;
    /** Unset 1. */
    public final @Nullable FieldValue<GlideContext, Integer> wear;
    /** Unset {@code speedLost * 10 - 3}. */
    public final @Nullable FieldValue<GlideContext, Float> wallDamage;
    /** Fall distance kept while sinking slower than 0.5 b/t; unset 1. */
    public final @Nullable FieldValue<GlideContext, Double> fallCap;

    private GlideConfig(Builder b) {
        this.canGlide = b.canGlide;
        this.glider = b.glider;
        this.startsInLiquid = b.startsInLiquid;
        this.wearInterval = b.wearInterval;
        this.wear = b.wear;
        this.wallDamage = b.wallDamage;
        this.fallCap = b.fallCap;
    }

    public GlideConfig fromBase(GlideConfig base) {
        Builder b = new Builder();
        b.mergeKnobs(this, base);
        return b.build();
    }

    public Builder toBuilder() { return new Builder(this); }
    public static Builder builder() { return new Builder(); }
    public static Builder builder(@Nullable GlideConfig base) { return base != null ? new Builder(base) : new Builder(); }

    public static final class Builder extends GlideConfigBuilderBase<Builder> {
        @Override protected Builder self() { return this; }
        Builder() {}
        Builder(GlideConfig c) { super(c); }
        public GlideConfig build() { return new GlideConfig(this); }
    }
}
