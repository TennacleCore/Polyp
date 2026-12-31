package io.github.term4.polyp.mechanics.projectile.types;

import io.github.term4.polyp.fx.Fx;
import io.github.term4.polyp.mechanics.projectile.ProjectileSnapshot;
import io.github.term4.polyp.mechanics.projectile.entities.ExperienceBottleEntity;
import io.github.term4.polyp.mechanics.projectile.entities.ProjectileEntity;
import net.kyori.adventure.key.Key;
import net.minestom.server.entity.Entity;
import net.minestom.server.entity.EntityType;
import net.minestom.server.item.Material;
import org.jetbrains.annotations.Nullable;

/** {@code ExperienceBottleItem}: a use lobs an {@link ExperienceBottleEntity}. */
public final class ExperienceBottle extends ThrowableItemType {

    public static final Key KEY = Key.key("minecraft:experience_bottle");
    public static final ExperienceBottle INSTANCE = new ExperienceBottle();

    private ExperienceBottle() {
        super(KEY, "Experience Bottle", EntityType.EXPERIENCE_BOTTLE, Material.EXPERIENCE_BOTTLE);
    }

    @Override protected Key throwSound() { return Fx.THROW_EXPERIENCE_BOTTLE; }

    @Override
    public ProjectileEntity createEntity(@Nullable Entity shooter, ProjectileSnapshot snap, ProjectileTypeConfig effectiveConfig) {
        return new ExperienceBottleEntity(shooter, entityType(), snap, effectiveConfig);
    }
}
