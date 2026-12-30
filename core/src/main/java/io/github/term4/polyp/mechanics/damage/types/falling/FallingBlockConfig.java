package io.github.term4.polyp.mechanics.damage.types.falling;

import io.github.term4.polyp.codegen.GenerateBuilder;
import io.github.term4.polyp.config.ConfigBuilder;
import io.github.term4.polyp.config.FieldValue;
import io.github.term4.polyp.mechanics.damage.DamageConfigResolver.DamageContext;
import io.github.term4.polyp.mechanics.damage.types.DamageTypeConfig;
import net.kyori.adventure.key.Key;
import org.jetbrains.annotations.Nullable;

import java.util.function.Function;

/** Config for a block that hurts where it lands: {@code perBlock} for each counted block fallen, up to {@code maxDamage}. */
@GenerateBuilder
public final class FallingBlockConfig extends DamageTypeConfig {

    public final @Nullable FieldValue<DamageContext, Double> perBlock;
    public final @Nullable FieldValue<DamageContext, Double> maxDamage;
    /** The chance a landing chips an anvil one stage; the {@link FallingHit} rides the context. Unset, never. */
    public final @Nullable FieldValue<DamageContext, Double> chipChance;

    private FallingBlockConfig(Builder b) {
        super(b.common);
        this.perBlock = b.perBlock;
        this.maxDamage = b.maxDamage;
        this.chipChance = b.chipChance;
    }

    public double chipChance(DamageContext ctx) {
        Double v = resolve(chipChance, ctx);
        return v != null ? v : 0;
    }

    /** Explicit {@code baseAmount} when set, else the fall's. */
    @Override
    public @Nullable Double baseAmount(DamageContext ctx) {
        Double explicit = super.baseAmount(ctx);
        if (explicit != null) return explicit;
        FallingHit hit = ctx.detail(FallingHit.class);
        Double each = resolve(perBlock, ctx), max = resolve(maxDamage, ctx);
        if (hit == null || each == null) return 0.0;
        double amount = Math.floor(hit.blocks() * each);
        return max != null ? Math.min(amount, max) : amount;
    }

    @Override
    public DamageTypeConfig fromBase(DamageTypeConfig base) {
        DamageTypeConfig mergedCommon = super.fromBase(base);
        Builder b = new Builder();
        b.common.copyFrom(mergedCommon);
        if (base instanceof FallingBlockConfig f) b.mergeKnobs(this, f);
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

    public static final class Builder extends FallingBlockConfigBuilderBase<Builder> implements ConfigBuilder<FallingBlockConfig> {

        @Override protected Builder self() { return this; }
        private final DamageTypeConfig.Builder common = new DamageTypeConfig.Builder();

        public Builder key(Key key) { common.key(key); return this; }
        public Builder baseAmount(Double v) { common.baseAmount(v); return this; }
        public Builder baseAmount(Function<DamageContext, Double> fn) { common.baseAmount(fn); return this; }
        public Builder baseAmount(Double fallback, Function<DamageContext, Double> fn) { common.baseAmount(fallback, fn); return this; }
        public Builder invulTicks(Integer v) { common.invulTicks(v); return this; }
        public Builder invulTicks(Function<DamageContext, Integer> fn) { common.invulTicks(fn); return this; }
        public Builder invulTicks(Integer fallback, Function<DamageContext, Integer> fn) { common.invulTicks(fallback, fn); return this; }
        public Builder overdamage(Boolean v) { common.overdamage(v); return this; }
        public Builder overdamage(Function<DamageContext, Boolean> fn) { common.overdamage(fn); return this; }
        public Builder overdamage(Boolean fallback, Function<DamageContext, Boolean> fn) { common.overdamage(fallback, fn); return this; }
        public Builder silent(Boolean v) { common.silent(v); return this; }
        public Builder silent(Function<DamageContext, Boolean> fn) { common.silent(fn); return this; }
        public Builder silent(Boolean fallback, Function<DamageContext, Boolean> fn) { common.silent(fallback, fn); return this; }
        public Builder overdamageSilent(Boolean v) { common.overdamageSilent(v); return this; }
        public Builder overdamageSilent(Function<DamageContext, Boolean> fn) { common.overdamageSilent(fn); return this; }
        public Builder overdamageSilent(Boolean fallback, Function<DamageContext, Boolean> fn) { common.overdamageSilent(fallback, fn); return this; }
        public Builder triggersInvul(Boolean v) { common.triggersInvul(v); return this; }
        public Builder triggersInvul(Function<DamageContext, Boolean> fn) { common.triggersInvul(fn); return this; }
        public Builder bypassInvul(Boolean v) { common.bypassInvul(v); return this; }
        public Builder bypassInvul(Function<DamageContext, Boolean> fn) { common.bypassInvul(fn); return this; }
        public Builder bypassImmune(Boolean v) { common.bypassImmune(v); return this; }
        public Builder bypassImmune(Function<DamageContext, Boolean> fn) { common.bypassImmune(fn); return this; }
        public Builder bypassArmor(Boolean v) { common.bypassArmor(v); return this; }
        public Builder bypassArmor(Function<DamageContext, Boolean> fn) { common.bypassArmor(fn); return this; }
        public Builder bypassEffects(Boolean v) { common.bypassEffects(v); return this; }
        public Builder bypassEffects(Function<DamageContext, Boolean> fn) { common.bypassEffects(fn); return this; }
        public Builder bypassEnchants(Boolean v) { common.bypassEnchants(v); return this; }
        public Builder bypassEnchants(Function<DamageContext, Boolean> fn) { common.bypassEnchants(fn); return this; }
        public Builder bypassAll(Boolean v) { common.bypassAll(v); return this; }
        public Builder bypassAll(Function<DamageContext, Boolean> fn) { common.bypassAll(fn); return this; }
        public Builder ownsVelocityBroadcast(Boolean v) { common.ownsVelocityBroadcast(v); return this; }
        public Builder ownsVelocityBroadcast(Function<DamageContext, Boolean> fn) { common.ownsVelocityBroadcast(fn); return this; }
        public Builder held(Boolean v) { common.held(v); return this; }
        public Builder held(Function<DamageContext, Boolean> fn) { common.held(fn); return this; }
        public Builder subConfig(Function<DamageContext, DamageTypeConfig> fn) { common.subConfig(fn); return this; }
        public Builder exhaustion(Float v) { common.exhaustion(v); return this; }
        public Builder exhaustion(Function<DamageContext, Float> fn) { common.exhaustion(fn); return this; }
        public Builder helmetFactor(Double v) { common.helmetFactor(v); return this; }
        public Builder helmetFactor(Function<DamageContext, Double> fn) { common.helmetFactor(fn); return this; }

        public FallingBlockConfig build() { return new FallingBlockConfig(this); }
    }
}
