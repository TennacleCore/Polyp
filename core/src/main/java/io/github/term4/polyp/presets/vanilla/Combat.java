package io.github.term4.polyp.presets.vanilla;

import io.github.term4.polyp.tracking.combat.CombatConfig;
import io.github.term4.polyp.tracking.combat.DeathMessage;
import io.github.term4.polyp.tracking.combat.KillCredit;

public final class Combat {

    private Combat() {}

    public static CombatConfig config() {
        return CombatConfig.builder()
                .combatTicks(300)
                .forgetTicks(100)
                .killCredit(KillCredit.lastHit(100))
                .deathMessage(DeathMessage.MODERN)
                .build();
    }
}
