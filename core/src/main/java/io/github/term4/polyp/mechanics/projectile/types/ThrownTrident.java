package io.github.term4.polyp.mechanics.projectile.types;

import io.github.term4.polyp.mechanics.projectile.ProjectileSnapshot;
import io.github.term4.polyp.mechanics.projectile.entities.ProjectileEntity;
import io.github.term4.polyp.mechanics.projectile.entities.arrow.TridentEntity;
import net.kyori.adventure.key.Key;
import net.minestom.server.entity.Entity;
import net.minestom.server.entity.EntityType;
import org.jetbrains.annotations.Nullable;

public final class ThrownTrident extends ProjectileType {

    public static final Key KEY = Key.key("minecraft:trident");
    public static final ThrownTrident INSTANCE = new ThrownTrident();

    private ThrownTrident() { super(KEY, "Trident", EntityType.TRIDENT); }

    @Override
    public ProjectileEntity createEntity(@Nullable Entity shooter, ProjectileSnapshot snap, ProjectileTypeConfig effectiveConfig) {
        return new TridentEntity(shooter, entityType(), snap, effectiveConfig);
    }
}
