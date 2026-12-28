package io.github.term4.polyp.mechanics.projectile.types;

import io.github.term4.polyp.mechanics.projectile.ProjectileSnapshot;
import io.github.term4.polyp.mechanics.projectile.entities.LingeringPotionEntity;
import io.github.term4.polyp.mechanics.projectile.entities.ProjectileEntity;
import net.kyori.adventure.key.Key;
import net.minestom.server.entity.Entity;
import net.minestom.server.entity.EntityType;
import net.minestom.server.item.Material;
import org.jetbrains.annotations.Nullable;

/** Thrown like a splash potion; leaves the type config's {@code cloud} where it lands. */
public final class LingeringPotion extends ThrowableItemType {

    public static final Key KEY = Key.key("minecraft:lingering_potion");
    public static final LingeringPotion INSTANCE = new LingeringPotion();

    private LingeringPotion() {
        super(KEY, "Lingering Potion", EntityType.LINGERING_POTION, Material.LINGERING_POTION);
    }

    @Override
    public ProjectileEntity createEntity(@Nullable Entity shooter, ProjectileSnapshot snap, ProjectileTypeConfig effectiveConfig) {
        return new LingeringPotionEntity(shooter, entityType(), snap, effectiveConfig);
    }
}
