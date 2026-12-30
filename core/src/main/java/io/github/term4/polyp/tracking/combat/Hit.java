package io.github.term4.polyp.tracking.combat;

import io.github.term4.polyp.mechanics.damage.DamageSnapshot;
import net.minestom.server.entity.LivingEntity;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/**
 * One landed hit in a {@link CombatLog}.
 *
 * @param amount       after mitigation, overkill and absorbed hearts included; 0 for a snowball
 * @param tick         on the victim's combat clock
 * @param fallDistance blocks fallen when it landed
 * @param climbing     vanilla's {@code FallLocation} id ({@code ladder}, {@code vines}, {@code water}), null on open ground or in the air
 */
public record Hit(@NotNull DamageSnapshot snapshot, float amount, long tick, float fallDistance, @Nullable String climbing) {

    /** Who dealt it, a projectile's shooter included; null for the world, and for a self-inflicted hit. */
    public @Nullable LivingEntity attacker() {
        return snapshot.source() instanceof LivingEntity living && living != snapshot.target() ? living : null;
    }
}
