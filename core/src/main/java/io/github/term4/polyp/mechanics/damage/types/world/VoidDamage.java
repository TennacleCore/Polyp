package io.github.term4.polyp.mechanics.damage.types.world;

import io.github.term4.polyp.mechanics.damage.DamageProducers;
import io.github.term4.polyp.mechanics.damage.DamageSnapshot;
import io.github.term4.polyp.mechanics.damage.DamageSystem;
import io.github.term4.polyp.mechanics.damage.EnvironmentalDamageType;
import io.github.term4.polyp.mechanics.damage.types.VanillaTypes;
import io.github.term4.polyp.world.MechanicsWorld;
import net.kyori.adventure.key.Key;
import net.minestom.server.entity.Entity;
import net.minestom.server.entity.LivingEntity;

/** Below the world ({@code minecraft:out_of_world}): the blocks under its floor ride {@code detail} as a {@code Double}. */
public final class VoidDamage extends EnvironmentalDamageType {

    public static final Key KEY = Key.key("minecraft:out_of_world");
    public static final VoidDamage INSTANCE = new VoidDamage();

    private VoidDamage() {
        super(KEY, "Void", VanillaTypes.OUT_OF_WORLD);
    }

    // vanilla's void reaches creative too; the type's bypassImmune decides
    @Override public boolean reachesExempt() { return true; }

    @Override
    public void tick(Entity entity, DamageSystem sys) {
        if (!(entity instanceof LivingEntity) || entity.getInstance() == null) return;
        double depth = MechanicsWorld.of(entity).dimension().minY() - entity.getPosition().y();
        if (depth > 0) DamageProducers.emit(sys, DamageSnapshot.of(entity, this).withDetail(depth));
    }
}
