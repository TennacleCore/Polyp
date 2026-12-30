package io.github.term4.polyp.mechanics.damage.types.cactus;

import io.github.term4.polyp.mechanics.damage.DamageProducers;
import io.github.term4.polyp.mechanics.damage.DamageSystem;
import io.github.term4.polyp.mechanics.damage.EnvironmentalDamageTicker;
import io.github.term4.polyp.mechanics.damage.EnvironmentalDamageType;
import io.github.term4.polyp.util.BlockContact;
import io.github.term4.polyp.mechanics.damage.types.DamageTypeConfig;
import io.github.term4.polyp.mechanics.damage.types.VanillaTypes;
import net.kyori.adventure.key.Key;
import net.minestom.server.entity.Entity;
import net.minestom.server.instance.block.Block;

// onTouch rejected: it fits cactus's inset shape, but only fires for blocks carrying a BlockHandler - which a library
//  can't guarantee on every cactus in every world. The entity-side scan below is world-agnostic. Revisit only if the lib owns block placement.
/**
 * Cactus contact damage ({@code minecraft:cactus}). Vanilla 1.8: 1.0 damage attempted every tick while overlapping a
 * cactus collision shape (inset 1/16, not the full cell); the invul window gates the cadence. Self-driven via
 * {@link EnvironmentalDamageTicker}; tunables come from the type's {@link DamageTypeConfig}.
 */
public final class CactusDamage extends EnvironmentalDamageType {

    public static final Key KEY = Key.key("minecraft:cactus");
    public static final CactusDamage INSTANCE = new CactusDamage();

    private CactusDamage() {
        super(KEY, "Cactus", VanillaTypes.CACTUS);
    }

    @Override
    public void tick(Entity entity, DamageSystem sys) {
        // cell contact, not the 1/16-inset shape: 1.8 doBlockCollisions walks CELLS (bounds only gate movement)
        if (!BlockContact.touching(entity, b -> b.compare(Block.CACTUS))) return;
        DamageProducers.emit(sys, entity, this);
    }
}
