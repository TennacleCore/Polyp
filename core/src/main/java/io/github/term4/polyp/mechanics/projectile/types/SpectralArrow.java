package io.github.term4.polyp.mechanics.projectile.types;

import io.github.term4.polyp.mechanics.projectile.ProjectileSnapshot;
import io.github.term4.polyp.mechanics.projectile.entities.ProjectileEntity;
import io.github.term4.polyp.mechanics.projectile.entities.arrow.ArrowEntity;
import net.kyori.adventure.key.Key;
import net.minestom.server.entity.Entity;
import net.minestom.server.entity.EntityType;
import org.jetbrains.annotations.Nullable;

/** An {@link ArrowEntity} on the spectral arrow's entity type; its Glowing is the preset's {@code hitEffects}. */
public final class SpectralArrow extends ProjectileType {

    public static final Key KEY = Key.key("minecraft:spectral_arrow");
    public static final SpectralArrow INSTANCE = new SpectralArrow();

    private SpectralArrow() { super(KEY, "Spectral Arrow", EntityType.SPECTRAL_ARROW); }

    @Override
    public ProjectileEntity createEntity(@Nullable Entity shooter, ProjectileSnapshot snap, ProjectileTypeConfig effectiveConfig) {
        return new ArrowEntity(shooter, entityType(), snap, effectiveConfig);
    }
}
