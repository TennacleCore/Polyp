package io.github.term4.polyp.mechanics.damage.types.floor;

import net.minestom.server.entity.Entity;
import io.github.term4.polyp.mechanics.attribute.defense.ProtectionCategory;
import io.github.term4.polyp.mechanics.damage.DamageProducers;
import io.github.term4.polyp.mechanics.damage.DamageSystem;
import io.github.term4.polyp.mechanics.damage.EnvironmentalDamageType;
import io.github.term4.polyp.mechanics.damage.types.VanillaTypes;
import io.github.term4.polyp.world.MechanicsWorld;
import net.kyori.adventure.key.Key;
import net.minestom.server.entity.LivingEntity;
import net.minestom.server.instance.block.Block;

import java.util.Set;

/** Magma underfoot ({@code minecraft:hot_floor}, 26 {@code MagmaBlock.stepOn}): every grounded tick unless sneaking. */
public final class HotFloorDamage extends EnvironmentalDamageType {

    public static final Key KEY = Key.key("minecraft:hot_floor");
    public static final HotFloorDamage INSTANCE = new HotFloorDamage();

    private HotFloorDamage() {
        super(KEY, "Hot floor", VanillaTypes.HOT_FLOOR);
    }

    @Override public Set<ProtectionCategory> protectionCategories() { return Set.of(ProtectionCategory.FIRE); }

    @Override
    public void tick(Entity entity, DamageSystem sys) {
        if (!(entity instanceof LivingEntity living)) return;
        if (!living.isOnGround() || living.isSneaking()) return;
        // getOnPosLegacy
        Block on = MechanicsWorld.viewed(living).getBlock(living.getPosition().sub(0, 0.2, 0));
        if (on.compare(Block.MAGMA_BLOCK)) DamageProducers.emit(sys, living, this);
    }
}
