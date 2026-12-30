package io.github.term4.polyp.mechanics.attack;

import net.minestom.server.entity.EntityType;

import java.util.Set;

/**
 * Tuning for {@link SwingStrikes}: a left click with no attack packet still hits an entity of {@code targets} the
 * server's look ray meets within {@code reach}.
 *
 * @param digStarts    a dig start strikes too (the click on the block the entity sits on)
 * @param ownSwing     the swing after a use packet is that use's, never a strike
 */
public record SwingStrikeConfig(Set<EntityType> targets, double reach, boolean digStarts, boolean ownSwing) {

    /** MineMen 1.21's fast crystals, captured 2026-12-29. */
    public static SwingStrikeConfig crystals() {
        return new SwingStrikeConfig(Set.of(EntityType.END_CRYSTAL), 3.0, true, true);
    }
}
