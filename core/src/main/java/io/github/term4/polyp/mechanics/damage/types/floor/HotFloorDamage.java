package io.github.term4.polyp.mechanics.damage.types.floor;

import io.github.term4.polyp.Polyp;
import io.github.term4.polyp.mechanics.attribute.defense.ProtectionCategory;
import io.github.term4.polyp.mechanics.damage.DamageProducers;
import io.github.term4.polyp.mechanics.damage.DamageSystem;
import io.github.term4.polyp.mechanics.damage.EnvironmentalDamageTicker;
import io.github.term4.polyp.mechanics.damage.EnvironmentalTickProducer;
import io.github.term4.polyp.mechanics.damage.types.DamageType;
import io.github.term4.polyp.mechanics.damage.types.DamageTypeConfig;
import io.github.term4.polyp.mechanics.damage.types.VanillaTypes;
import io.github.term4.polyp.world.MechanicsWorld;
import net.kyori.adventure.key.Key;
import net.minestom.server.entity.LivingEntity;
import net.minestom.server.instance.block.Block;

import java.util.Set;

/** Magma underfoot ({@code minecraft:hot_floor}, 26 {@code MagmaBlock.stepOn}): every grounded tick unless sneaking. */
public final class HotFloorDamage extends DamageType implements EnvironmentalTickProducer {

    public static final Key KEY = Key.key("minecraft:hot_floor");
    public static final HotFloorDamage INSTANCE = new HotFloorDamage();

    private boolean registered;

    private HotFloorDamage() {
        super(KEY, "Hot floor", VanillaTypes.HOT_FLOOR, DamageTypeConfig.builder(KEY).build());
    }

    @Override public Set<ProtectionCategory> protectionCategories() { return Set.of(ProtectionCategory.FIRE); }

    @Override
    public void enable(DamageSystem system, Polyp polyp) {
        EnvironmentalDamageTicker.instance().bind(system);
        if (!registered) {
            EnvironmentalDamageTicker.instance().register(this);
            registered = true;
        }
    }

    @Override
    public void disable() {
        if (registered) {
            EnvironmentalDamageTicker.instance().unregister(this);
            registered = false;
        }
    }

    @Override
    public void tick(LivingEntity living, DamageSystem sys) {
        if (!living.isOnGround() || living.isSneaking()) return;
        // getOnPosLegacy
        Block on = MechanicsWorld.viewed(living).getBlock(living.getPosition().sub(0, 0.2, 0));
        if (on.compare(Block.MAGMA_BLOCK)) DamageProducers.emit(sys, living, this);
    }
}
