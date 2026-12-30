package io.github.term4.polyp.mechanics.damage;

import io.github.term4.polyp.Services;
import io.github.term4.polyp.mechanics.damage.DamageConfigResolver.DamageContext;
import io.github.term4.polyp.mechanics.damage.DamageConfigResolver.ResolvedDamageConfig;

/**
 * Computes the base damage amount for a snapshot (type-specific modifiers are applied by the producer first). Mirrors
 * KnockbackCalculator.
 */
public final class DamageCalculator {

    private final Services services;
    private static final DamageConfig UNSET = DamageConfig.builder().build();

    public DamageCalculator(Services services) {
        this.services = services;
    }

    public ResolvedDamageConfig resolveConfig(DamageSnapshot snap) {
        return DamageConfigResolver.resolve(snap.config() != null ? snap.config() : UNSET, DamageContext.of(snap, services));
    }

    public DamageResult compute(DamageSnapshot snap) {
        ResolvedDamageConfig cfg = resolveConfig(snap);
        return new DamageResult(cfg.baseAmount(), cfg);
    }

    /** {@code config} is what {@code amount} was read from: the caller reuses it instead of resolving again. */
    public record DamageResult(float amount, ResolvedDamageConfig config) {}
}
