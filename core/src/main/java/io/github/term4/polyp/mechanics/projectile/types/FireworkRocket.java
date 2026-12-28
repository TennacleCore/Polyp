package io.github.term4.polyp.mechanics.projectile.types;

import io.github.term4.polyp.mechanics.projectile.ProjectileSnapshot;
import io.github.term4.polyp.mechanics.projectile.entities.FireworkEntity;
import io.github.term4.polyp.mechanics.projectile.entities.ProjectileEntity;
import net.kyori.adventure.key.Key;
import net.minestom.server.entity.Entity;
import net.minestom.server.entity.EntityType;
import org.jetbrains.annotations.Nullable;

/** A rocket fired from a crossbow ({@code shotAtAngle}). */
public final class FireworkRocket extends ProjectileType {

    public static final Key KEY = Key.key("minecraft:firework_rocket");
    public static final FireworkRocket INSTANCE = new FireworkRocket();

    private FireworkRocket() { super(KEY, "Firework Rocket", EntityType.FIREWORK_ROCKET); }

    @Override
    public ProjectileEntity createEntity(@Nullable Entity shooter, ProjectileSnapshot snap, ProjectileTypeConfig effectiveConfig) {
        return new FireworkEntity(shooter, entityType(), snap, effectiveConfig);
    }
}
