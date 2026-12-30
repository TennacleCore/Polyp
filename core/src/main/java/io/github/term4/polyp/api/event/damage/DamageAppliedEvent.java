package io.github.term4.polyp.api.event.damage;

import org.jetbrains.annotations.NotNull;
import net.minestom.server.event.trait.EntityEvent;
import io.github.term4.polyp.world.WorldEvent;
import io.github.term4.polyp.world.MechanicsWorld;
import io.github.term4.polyp.Services;
import io.github.term4.polyp.mechanics.damage.DamageSnapshot;
import io.github.term4.polyp.mechanics.damage.DamageSystem.DamageOutcome;
import io.github.term4.polyp.mechanics.damage.types.DamageType;
import net.minestom.server.entity.Entity;
import net.minestom.server.item.ItemStack;
import org.jetbrains.annotations.Nullable;

/**
 * Fired after a damage instance has been applied - informational. Carries the amount actually {@link #dealt()} and the
 * {@link #outcome()}. The post-damage counterpart to {@link PreDamageEvent} / {@link DamageEvent}.
 */
public final class DamageAppliedEvent implements WorldEvent, EntityEvent {

    private final DamageSnapshot snapshot;
    private final Services services;
    private final float dealt;
    private final float absorbed;
    private final DamageOutcome outcome;
    private final boolean blocked;
    private final boolean fatalCancelled;

    public DamageAppliedEvent(DamageSnapshot snapshot, float dealt, DamageOutcome outcome, Services services) {
        this(snapshot, dealt, 0f, outcome, false, false, services);
    }

    public DamageAppliedEvent(DamageSnapshot snapshot, float dealt, DamageOutcome outcome, boolean blocked,
                              Services services) {
        this(snapshot, dealt, 0f, outcome, blocked, false, services);
    }

    public DamageAppliedEvent(DamageSnapshot snapshot, float dealt, float absorbed, DamageOutcome outcome, boolean blocked,
                              boolean fatalCancelled, Services services) {
        this.fatalCancelled = fatalCancelled;
        this.blocked = blocked;
        this.snapshot = snapshot;
        this.services = services;
        this.dealt = dealt;
        this.absorbed = absorbed;
        this.outcome = outcome;
    }

    public DamageSnapshot snapshot() { return snapshot; }

    public Services services() { return services; }

    /** Amount actually applied (after overdamage/mitigation); {@code 0} for a zero-damage hit (an egg, a snowball) or a {@link #fatalCancelled} one. */
    public float dealt() { return dealt; }

    /** The part of {@link #dealt()} absorption hearts took instead of health. */
    public float absorbed() { return absorbed; }

    public DamageOutcome outcome() { return outcome; }

    /**
     * Whether a block took something off the damage this hit landed. A hit the i-frame window swallows fires no
     * applied event at all, so a block that changed nothing never reads true here - unlike
     * {@code BlockingDamageEvent}, which is the veto seam and fires on the decision.
     */
    public boolean blocked() { return blocked; }

    /** A killing blow a {@link FatalDamageEvent} listener cancelled: it dealt nothing, and the listener owns the death. */
    public boolean fatalCancelled() { return fatalCancelled; }

    public DamageType type() { return snapshot.type(); }
    public Entity target() { return snapshot.target(); }
    /** The victim's gameplay world. */
    public MechanicsWorld world() { return MechanicsWorld.find(target()); }
    public @Nullable Entity source() { return snapshot.source(); }
    /** The attacker's weapon, or {@code null}. */
    public @Nullable ItemStack item() { return snapshot.item(); }

    @Override public @NotNull Entity getEntity() { return target(); }
}
