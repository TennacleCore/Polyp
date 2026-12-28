package io.github.term4.polyp.mechanics.projectile.entities;

import io.github.term4.polyp.config.FieldValue;
import io.github.term4.polyp.mechanics.attribute.catalog.PotionColors;
import io.github.term4.polyp.mechanics.projectile.ProjectileConfigResolver.ProjectileContext;
import io.github.term4.polyp.mechanics.projectile.ProjectileSnapshot;
import io.github.term4.polyp.mechanics.projectile.cloud.CloudConfig;
import io.github.term4.polyp.mechanics.projectile.cloud.PotionCloud;
import io.github.term4.polyp.mechanics.projectile.types.ProjectileTypeConfig;
import io.github.term4.polyp.world.MechanicsWorld;
import net.minestom.server.color.AlphaColor;
import net.minestom.server.component.DataComponents;
import net.minestom.server.coordinate.Point;
import net.minestom.server.coordinate.Pos;
import net.minestom.server.entity.Entity;
import net.minestom.server.entity.EntityType;
import net.minestom.server.item.ItemStack;
import net.minestom.server.item.Material;
import net.minestom.server.particle.Particle;
import net.minestom.server.potion.CustomPotionEffect;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/** {@code ThrownLingeringPotion.onHitAsPotion}: a cloud at the struck body's feet, or where the potion broke. */
public class LingeringPotionEntity extends SplashPotionEntity {

    private final @Nullable CloudConfig cloud;

    public LingeringPotionEntity(@Nullable Entity shooter, @NotNull EntityType entityType,
                                 ProjectileSnapshot snap, ProjectileTypeConfig effectiveConfig) {
        super(shooter, entityType, snap, effectiveConfig);
        this.cloud = FieldValue.resolve(effectiveConfig.cloud, ProjectileContext.of(snap, services()));
    }

    @Override
    protected Material defaultItem() { return Material.LINGERING_POTION; }

    @Override
    protected void release(ItemStack item, List<CustomPotionEffect> payload, Point at, @Nullable Entity hitEntity, float durationScale) {
        if (cloud == null) return;
        int rgb = PotionColors.color(item.get(DataComponents.POTION_CONTENTS), payload);
        Particle particle = Particle.ENTITY_EFFECT.withColor(new AlphaColor(255, rgb >> 16 & 0xFF, rgb >> 8 & 0xFF, rgb & 0xFF));
        PotionCloud spawned = new PotionCloud(cloud, PotionCloud.scaled(payload, durationScale), getShooter(), particle);
        Pos where = hitEntity != null ? hitEntity.getPosition() : Pos.fromPoint(at);
        MechanicsWorld.of(this).spawn(spawned, where.withView(0, 0));
    }
}
