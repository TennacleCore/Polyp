package io.github.term4.polyp.presets.vanilla18;

import io.github.term4.polyp.mechanics.attribute.AttributeSystem;
import io.github.term4.polyp.Services;
import io.github.term4.polyp.api.event.attack.AttackEvent;
import io.github.term4.polyp.item.Enchants;
import io.github.term4.polyp.mechanics.attack.AttackConfig;
import io.github.term4.polyp.mechanics.attack.AttackSteps;
import io.github.term4.polyp.mechanics.attribute.catalog.enchant.Knockback;
import io.github.term4.polyp.mechanics.damage.DamageSystem;
import io.github.term4.polyp.tracking.SprintTracker;
import net.minestom.server.entity.Player;

/** Vanilla 1.8 attack config + the legacy (pre-1.9) combat ruleset; also the {@code AttackConfigResolver} fallback. */
public final class Attack {

    private Attack() {}

    public static AttackConfig config() {
        return AttackConfig.builder()
                .enabled(true)
                .ruleset(ruleset())
                .criticalRule(AttackEvent.CriticalRule.vanilla())
                .fullHitScale(AttackConfig.VANILLA_FULL_HIT_SCALE)
                .reachPadding(AttackConfig.VANILLA_REACH_PADDING)
                .deadHitTicks(AttackConfig.PAPER_DEAD_HIT_TICKS)
                .legacySightGate(true)
                .suppressSprintResetEcho(false)
                .build();
    }

    public static AttackEvent.AttackRule.Ruleset ruleset() {
        return LegacyAttack::new;
    }

    private record LegacyAttack(Services services) implements AttackEvent.AttackRule {
        @Override public void processAttack(AttackEvent event) {
            AttackSteps.hold(event, services, () -> land(event));
        }

        private void land(AttackEvent event) {
            DamageSystem.DamageOutcome result = AttackSteps.damage(event, services);
            if (result == DamageSystem.DamageOutcome.FRESH_DAMAGE) {
                AttackSteps.sparkles(event, services, AttackSteps.magic(event, services));
                // the sprint +1 is added in the calculator
                AttackSteps.knockback(event, services, AttackSteps.knockbackLevel(event.attacker(), event.item()), null);
            }
            if (result.landed()) {
                AttributeSystem.postAttack(services, event.target(), event.attacker());
                AttackSteps.wear(event, services);
                AttackSteps.afterHit(event, AttackSteps.knockbackLevel(event.attacker(), event.item()) > 0 || sprintingForKb(event));
            }
        }

        /** Vanilla's {@code i > 0} sprint-KB gate. */
        private boolean sprintingForKb(AttackEvent event) {
            if (!(event.attacker() instanceof Player p)) return false;
            return services.sprintTracker() != null
                    ? SprintTracker.wasRecentlySprinting(services.sprintTracker(), p, 0)
                    : p.isSprinting();
        }
    }
}
