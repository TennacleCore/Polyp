package io.github.term4.polyp.mechanics.damage.types.burning;

import io.github.term4.polyp.mechanics.attribute.defense.ProtectionCategory;
import io.github.term4.polyp.mechanics.damage.DamageProducers;
import io.github.term4.polyp.mechanics.damage.DamageSnapshot;
import io.github.term4.polyp.mechanics.damage.DamageSystem;
import io.github.term4.polyp.mechanics.damage.EnvironmentalDamageType;
import io.github.term4.polyp.mechanics.damage.types.VanillaTypes;
import io.github.term4.polyp.util.BlockContact;
import net.kyori.adventure.key.Key;
import net.minestom.server.entity.Entity;
import net.minestom.server.entity.LivingEntity;
import net.minestom.server.instance.block.Block;

import java.util.Set;

/** A lit campfire touched ({@code minecraft:campfire}), without setting alight; the block rides {@code detail}. */
public final class CampfireDamage extends EnvironmentalDamageType {

    public static final Key KEY = Key.key("minecraft:campfire");
    public static final CampfireDamage INSTANCE = new CampfireDamage();

    private CampfireDamage() {
        super(KEY, "Campfire", VanillaTypes.CAMPFIRE);
    }

    @Override public Set<ProtectionCategory> protectionCategories() { return Set.of(ProtectionCategory.FIRE); }

    @Override
    public void tick(Entity entity, DamageSystem sys) {
        if (!(entity instanceof LivingEntity)) return;
        Block[] touched = new Block[1];
        BlockContact.scan(entity, block -> {
            boolean soul = block.compare(Block.SOUL_CAMPFIRE);
            if ((soul || block.compare(Block.CAMPFIRE)) && "true".equals(block.getProperty("lit"))) touched[0] = block;
            return soul && touched[0] == block;
        });
        if (touched[0] != null) DamageProducers.emit(sys, DamageSnapshot.of(entity, this).withDetail(touched[0]));
    }
}
