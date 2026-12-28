package io.github.term4.polyp.mechanics.attribute.catalog.effect;

import io.github.term4.polyp.Services;
import io.github.term4.polyp.mechanics.attribute.source.Behavior;
import io.github.term4.polyp.mechanics.attribute.source.EntitySource;
import io.github.term4.polyp.mechanics.damage.DamageSnapshot;
import io.github.term4.polyp.mechanics.damage.DamageSystem;
import io.github.term4.polyp.mechanics.damage.types.DamageType;
import net.kyori.adventure.key.Key;
import net.minestom.server.entity.Entity;
import net.minestom.server.entity.LivingEntity;

import java.util.Objects;
import java.util.function.IntToDoubleFunction;
import java.util.function.IntUnaryOperator;

/** An effect that hurts its bearer on a cadence of the remaining duration (vanilla poison, wither). */
public final class DamageOverTime extends EntitySource {

    /** Vanilla's {@code base >> amplifier}, every tick once that reaches 0. */
    public static IntUnaryOperator halving(int base) {
        return level -> Math.max(1, base >> (level - 1));
    }

    private final DamageType type;
    private final IntUnaryOperator interval;
    private final IntToDoubleFunction amount;
    private final float spareAtOrBelow;
    private final Behavior behavior;

    private DamageOverTime(Builder b) {
        super(b.key);
        this.type = Objects.requireNonNull(b.type, "type");
        this.interval = b.interval;
        this.amount = b.amount;
        this.spareAtOrBelow = b.spareAtOrBelow;
        this.behavior = new Behavior() {
            @Override public int tickInterval(int level) { return interval.applyAsInt(level); }
            @Override public void onTick(Services services, Entity entity, int level) { hurt(services, entity, level); }
        };
    }

    public static Builder builder(Key key) { return new Builder(key); }

    public DamageType type() { return type; }

    @Override public Behavior behavior() { return behavior; }

    private void hurt(Services services, Entity entity, int level) {
        if (!(entity instanceof LivingEntity living) || living.getHealth() <= spareAtOrBelow) return;
        DamageSystem damage = services.damage();
        if (damage == null) return;
        DamageSnapshot snap = DamageSnapshot.of(living, type).withAmount((float) amount.applyAsDouble(level));
        if (DamageSystem.typeEnabled(damage.contextFor(snap))) damage.apply(snap);
    }

    public static final class Builder {
        private final Key key;
        private DamageType type;
        private IntUnaryOperator interval = halving(20);
        private IntToDoubleFunction amount = level -> 1.0;
        private float spareAtOrBelow = 0f;

        private Builder(Key key) { this.key = key; }

        public Builder type(DamageType type) { this.type = type; return this; }

        /** Ticks between hits per level; 0 = never. */
        public Builder interval(IntUnaryOperator interval) { this.interval = interval; return this; }

        public Builder amount(double amount) { return amount(level -> amount); }

        public Builder amount(IntToDoubleFunction amount) { this.amount = amount; return this; }

        /** No hit while health is at or below this (vanilla poison: 1). */
        public Builder spareAtOrBelow(float health) { this.spareAtOrBelow = health; return this; }

        public DamageOverTime build() { return new DamageOverTime(this); }
    }
}
