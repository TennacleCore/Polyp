package io.github.term4.polyp.mechanics.projectile.types;

import io.github.term4.polyp.fx.Fx;
import io.github.term4.polyp.mechanics.projectile.ProjectileSnapshot;
import io.github.term4.polyp.mechanics.projectile.entities.ProjectileEntity;
import io.github.term4.polyp.mechanics.projectile.entities.WindChargeEntity;
import net.kyori.adventure.key.Key;
import net.minestom.server.entity.Entity;
import net.minestom.server.entity.EntityType;
import net.minestom.server.item.Material;
import org.jetbrains.annotations.Nullable;

/** {@code WindChargeItem}: a use shoots a {@link WindChargeEntity}; its flight is the preset's. */
public final class WindCharge extends ThrowableItemType {

    public static final Key KEY = Key.key("minecraft:wind_charge");
    public static final WindCharge INSTANCE = new WindCharge();

    private WindCharge() {
        super(KEY, "Wind Charge", EntityType.WIND_CHARGE, Material.WIND_CHARGE);
    }

    @Override protected Key throwSound() { return Fx.THROW_WIND_CHARGE; }

    @Override
    public ProjectileEntity createEntity(@Nullable Entity shooter, ProjectileSnapshot snap, ProjectileTypeConfig effectiveConfig) {
        return new WindChargeEntity(shooter, entityType(), snap, effectiveConfig);
    }
}
