package io.github.term4.polyp.tracking.combat;

import net.kyori.adventure.text.Component;
import net.minestom.server.entity.LivingEntity;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** What has hit {@link #victim()} lately, as it stood when asked for ({@link CombatTracker#of}). */
public final class CombatLog {

    private final LivingEntity victim;
    private final List<Hit> hits;
    private final long tick;
    private final long combatTicks;
    private final KillCredit credit;
    private final DeathMessage message;

    CombatLog(LivingEntity victim, List<Hit> hits, long tick, long combatTicks, KillCredit credit, DeathMessage message) {
        this.victim = victim;
        this.hits = List.copyOf(hits);
        this.tick = tick;
        this.combatTicks = combatTicks;
        this.credit = credit;
        this.message = message;
    }

    public @NotNull LivingEntity victim() { return victim; }

    /** Oldest first. */
    public @NotNull List<Hit> hits() { return hits; }

    public @Nullable Hit lastHit() { return hits.isEmpty() ? null : hits.getLast(); }

    /** The tick it was asked for, on the clock of {@link Hit#tick()}. */
    public long tick() { return tick; }

    /** Hit by a living attacker, and by anything since within {@link CombatConfig#combatTicks}. An attacker nobody hits is not in combat. */
    public boolean inCombat() { return combatTicks >= 0; }

    /** Ticks since combat began, 0 outside it. */
    public long combatTicks() { return Math.max(0, combatTicks); }

    /** Who a death now would be credited to, by {@link CombatConfig#killCredit}. */
    public @Nullable LivingEntity killer() { return credit.of(this); }

    /** Every other attacker, the most damage first. */
    public @NotNull List<LivingEntity> assists() {
        List<LivingEntity> others = new ArrayList<>(damageBy().keySet());
        others.remove(killer());
        return others;
    }

    /** Damage dealt by each attacker, the most first. */
    public @NotNull Map<LivingEntity, Float> damageBy() {
        Map<LivingEntity, Float> sums = new LinkedHashMap<>();
        for (Hit hit : hits) if (hit.attacker() != null) sums.merge(hit.attacker(), hit.amount(), Float::sum);
        Map<LivingEntity, Float> sorted = new LinkedHashMap<>();
        sums.entrySet().stream().sorted(Map.Entry.comparingByValue(Comparator.reverseOrder()))
                .forEach(e -> sorted.put(e.getKey(), e.getValue()));
        return sorted;
    }

    /** What a death to the last hit reads, by {@link CombatConfig#deathMessage}, else modern vanilla's; null is no message. */
    public @Nullable Component deathMessage() { return message.of(this); }
}
