package io.github.term4.polyp.tracking.combat;

import io.github.term4.polyp.config.FieldFns;
import net.minestom.server.entity.LivingEntity;
import net.minestom.server.entity.Player;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/** Who a death is credited to; null is nobody. */
@FunctionalInterface
public interface KillCredit {

    @Nullable LivingEntity of(@NotNull CombatLog log);

    /** 26's {@code getKillCredit}: the last player to hit within {@code ticks}, else the last mob. */
    static KillCredit lastHit(int ticks) {
        return log -> {
            LivingEntity mob = null;
            for (Hit hit : log.hits().reversed()) {
                if (log.tick() - hit.tick() > ticks) break;
                if (hit.attacker() instanceof Player player) return player;
                if (mob == null) mob = hit.attacker();
            }
            return mob;
        };
    }

    /** 1.8's: the hardest single hit in the log, a player's over a mob's unless under a third of it. */
    static KillCredit hardestHit() {
        return log -> {
            Hit player = null, any = null;
            for (Hit hit : log.hits()) {
                if (hit.attacker() == null) continue;
                if (hit.attacker() instanceof Player && (player == null || hit.amount() > player.amount())) player = hit;
                if (any == null || hit.amount() > any.amount()) any = hit;
            }
            if (player != null && player.amount() >= any.amount() / 3f) return player.attacker();
            return any != null ? any.attacker() : null;
        };
    }

    static void registerFactories() {
        FieldFns.register(KillCredit.class, "lastHit(ticks)", "the last player to hit within ticks, else the last mob",
                args -> lastHit(args.arity(1).integer(0)));
        FieldFns.register(KillCredit.class, "hardestHit", "1.8's: the hardest single hit", args -> hardestHit());
    }
}
