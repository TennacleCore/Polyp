package io.github.term4.polyp.mechanics.damage.types.freezing;

import io.github.term4.polyp.codegen.GenerateBuilder;
import io.github.term4.polyp.config.ConfigBuilder;
import io.github.term4.polyp.config.FieldValue;
import io.github.term4.polyp.mechanics.damage.DamageConfigResolver.DamageContext;
import io.github.term4.polyp.mechanics.damage.types.DamageTypeConfig;
import net.kyori.adventure.key.Key;
import org.jetbrains.annotations.Nullable;

import java.util.function.Function;

/** Config for {@link FreezeDamage}; {@code baseAmount} is the powder snow hit. */
@GenerateBuilder
public final class FreezeConfig extends DamageTypeConfig {

    public final @Nullable FieldValue<DamageContext, Integer> ticksToFreeze;
    /** Ticks lost each tick out of the cold. */
    public final @Nullable FieldValue<DamageContext, Integer> thawRate;
    public final @Nullable FieldValue<DamageContext, Integer> damageInterval;
    /** In place of {@code baseAmount} while the Freezing effect is on. */
    public final @Nullable FieldValue<DamageContext, Double> effectDamage;
    /** Movement speed taken off at fully frozen, scaled by how frozen. */
    public final @Nullable FieldValue<DamageContext, Double> slowdown;
    /** A burning body melts the powder snow it is in. */
    public final @Nullable FieldValue<DamageContext, Boolean> fireMelts;

    private FreezeConfig(Builder b) {
        super(b.common);
        this.ticksToFreeze = b.ticksToFreeze;
        this.thawRate = b.thawRate;
        this.damageInterval = b.damageInterval;
        this.effectDamage = b.effectDamage;
        this.slowdown = b.slowdown;
        this.fireMelts = b.fireMelts;
    }

    public @Nullable Integer ticksToFreeze(DamageContext ctx) { return resolve(ticksToFreeze, ctx); }
    public @Nullable Integer thawRate(DamageContext ctx) { return resolve(thawRate, ctx); }
    public @Nullable Integer damageInterval(DamageContext ctx) { return resolve(damageInterval, ctx); }
    public @Nullable Double effectDamage(DamageContext ctx) { return resolve(effectDamage, ctx); }
    public @Nullable Double slowdown(DamageContext ctx) { return resolve(slowdown, ctx); }
    public @Nullable Boolean fireMelts(DamageContext ctx) { return resolve(fireMelts, ctx); }

    @Override
    public DamageTypeConfig fromBase(DamageTypeConfig base) {
        DamageTypeConfig mergedCommon = super.fromBase(base);
        Builder b = new Builder();
        b.common.copyFrom(mergedCommon);
        if (base instanceof FreezeConfig f) b.mergeKnobs(this, f);
        else b.copyKnobs(this);
        return b.build();
    }

    public static Builder builder() { return new Builder(); }
    @Override
    public Builder toBuilder() {
        Builder b = new Builder();
        b.common.copyFrom(this);
        b.copyKnobs(this);
        return b;
    }

    public static final class Builder extends FreezeConfigBuilderBase<Builder> implements ConfigBuilder<FreezeConfig> {

        @Override protected Builder self() { return this; }
        private final DamageTypeConfig.Builder common = new DamageTypeConfig.Builder();

        public Builder key(Key key) { common.key(key); return this; }
        public Builder baseAmount(Double v) { common.baseAmount(v); return this; }
        public Builder baseAmount(Function<DamageContext, Double> fn) { common.baseAmount(fn); return this; }
        public Builder invulTicks(Integer v) { common.invulTicks(v); return this; }
        public Builder bypassArmor(Boolean v) { common.bypassArmor(v); return this; }

        public FreezeConfig build() { return new FreezeConfig(this); }
    }
}
