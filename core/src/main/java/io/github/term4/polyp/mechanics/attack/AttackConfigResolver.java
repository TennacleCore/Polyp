package io.github.term4.polyp.mechanics.attack;

import io.github.term4.polyp.codegen.CheckResolveOrder;
import net.minestom.server.entity.Entity;
import io.github.term4.polyp.config.SubjectContext;
import io.github.term4.polyp.Services;
import io.github.term4.polyp.presets.vanilla18.Attack;
import io.github.term4.polyp.api.event.attack.AttackEvent;
import io.github.term4.polyp.config.FieldValue;
import org.jetbrains.annotations.Nullable;

/** Resolves AttackConfig with context into plain values. */

@CheckResolveOrder
public final class AttackConfigResolver {

    private AttackConfigResolver() {}

    public record AttackContext(AttackSnapshot snap, Services services) implements SubjectContext {
        @Override public @Nullable Entity subject() { return snap().attacker(); }

        public static AttackContext of(AttackSnapshot snap, Services services) {
            return new AttackContext(snap, services);
        }
    }

    public static ResolvedAttackConfig resolve(AttackConfig config, AttackContext ctx) {
        if (config == null) return ResolvedAttackConfig.defaults();

        AttackConfig cfg = config.withOverlay(ctx);

        // no attack-level invul/buffering: the damage/knockback systems gate themselves
        return new ResolvedAttackConfig(
                FieldValue.resolve(cfg.enabled, ctx, true),
                FieldValue.resolve(cfg.ruleset, ctx, Attack.ruleset()),
                FieldValue.resolve(cfg.criticalRule, ctx, AttackEvent.CriticalRule.DEFAULT),
                FieldValue.resolve(cfg.fullHitScale, ctx, AttackConfig.VANILLA_FULL_HIT_SCALE),
                FieldValue.resolve(cfg.suppressSprintResetEcho, ctx, false),
                FieldValue.resolve(cfg.reachPadding, ctx),
                FieldValue.resolve(cfg.deadHitTicks, ctx),
                FieldValue.resolve(cfg.legacySightGate, ctx, false),
                FieldValue.resolve(cfg.charge, ctx, false),
                FieldValue.resolve(cfg.weaponUses, ctx, false),
                FieldValue.resolve(cfg.riptide, ctx),
                FieldValue.resolve(cfg.mace, ctx),
                FieldValue.resolve(cfg.lunge, ctx)
        );
    }

    public record ResolvedAttackConfig(
            boolean enabled,
            @Nullable AttackEvent.AttackRule.Ruleset ruleset,
            AttackEvent.CriticalRule criticalRule,
            double fullHitScale,
            boolean suppressSprintResetEcho,
            @Nullable Double reachPadding,
            @Nullable Integer deadHitTicks,
            boolean legacySightGate,
            boolean charge,
            boolean weaponUses,
            @Nullable RiptideConfig riptide,
            @Nullable MaceConfig mace,
            @Nullable LungeConfig lunge
    ) {
        public static ResolvedAttackConfig defaults() {
            return new ResolvedAttackConfig(
                    true,
                    Attack.ruleset(),
                    AttackEvent.CriticalRule.DEFAULT,
                    AttackConfig.VANILLA_FULL_HIT_SCALE,
                    false,
                    AttackConfig.VANILLA_REACH_PADDING,
                    AttackConfig.PAPER_DEAD_HIT_TICKS,
                    false,
                    false,
                    false,
                    null,
                    null,
                    null
            );
        }
    }
}
