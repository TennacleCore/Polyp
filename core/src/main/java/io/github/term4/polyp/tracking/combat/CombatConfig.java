package io.github.term4.polyp.tracking.combat;

import io.github.term4.polyp.codegen.GenerateBuilder;
import io.github.term4.polyp.config.FieldValue;
import io.github.term4.polyp.config.SubjectContext;
import net.minestom.server.entity.Entity;
import org.jetbrains.annotations.Nullable;

/** What {@link CombatTracker} makes of a victim's hits, via the {@code combat} profile member. */
@GenerateBuilder
public final class CombatConfig {

    /** {@code subject}: the victim. */
    public record CombatContext(@Nullable Entity subject) implements SubjectContext {}

    /** Ticks without a hit before combat ends; unset 300. */
    public final @Nullable FieldValue<CombatContext, Integer> combatTicks;
    /** Ticks without a hit before the log clears outside combat; unset 100. */
    public final @Nullable FieldValue<CombatContext, Integer> forgetTicks;
    /** Unset {@code KillCredit.lastHit(100)}. */
    public final @Nullable FieldValue<CombatContext, KillCredit> killCredit;
    /** The chat line and death screen of a player's death. Unset leaves Minestom's, which names no killer. */
    public final @Nullable FieldValue<CombatContext, DeathMessage> deathMessage;

    private CombatConfig(Builder b) {
        this.combatTicks = b.combatTicks;
        this.forgetTicks = b.forgetTicks;
        this.killCredit = b.killCredit;
        this.deathMessage = b.deathMessage;
    }

    public CombatConfig fromBase(CombatConfig base) {
        Builder b = new Builder();
        b.mergeKnobs(this, base);
        return b.build();
    }

    public Builder toBuilder() { return new Builder(this); }
    public static Builder builder() { return new Builder(); }
    public static Builder builder(@Nullable CombatConfig base) { return base != null ? new Builder(base) : new Builder(); }

    public static final class Builder extends CombatConfigBuilderBase<Builder> {
        @Override protected Builder self() { return this; }
        Builder() {}
        Builder(CombatConfig c) { super(c); }
        public CombatConfig build() { return new CombatConfig(this); }
    }
}
