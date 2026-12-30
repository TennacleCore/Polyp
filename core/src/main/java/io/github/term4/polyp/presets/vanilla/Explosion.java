package io.github.term4.polyp.presets.vanilla;

import io.github.term4.polyp.mechanics.damage.DifficultyScaling;
import io.github.term4.polyp.mechanics.explosion.BlockBreaking;
import io.github.term4.polyp.mechanics.explosion.PushEyes;
import io.github.term4.polyp.mechanics.projectile.entities.FireballEntity;
import io.github.term4.polyp.mechanics.explosion.ExplosionConfig;
import io.github.term4.polyp.mechanics.explosion.ExplosionExposure;
import io.github.term4.polyp.mechanics.explosion.PushReduction;
import net.minestom.server.entity.EntityType;

import java.util.Set;

/** Modern (26.1) explosion config: damage constant 7.0, unfloored (vs 1.8's 8.0, floored). */
public final class Explosion {

    private Explosion() {}

    /** {@code #redirectable_projectile}. */
    public static final Set<EntityType> REDIRECTABLE = Set.of(EntityType.FIREBALL, EntityType.WIND_CHARGE, EntityType.BREEZE_WIND_CHARGE);

    public static ExplosionConfig config() {
        return ExplosionConfig.builder()
                .power(4.0) // TNT default radius
                .damageConstant(7.0)
                .floorDamage(false)
                .difficultyScaling(DifficultyScaling.MODERN)
                .knockbackMultiplier(1.0)
                .pushEye(PushEyes::modern)
                .pushReduction(PushReduction.MODERN)
                .exposure(ExplosionExposure.Rays.MODERN)
                .redirects(e -> REDIRECTABLE.contains(e.getEntityType()))
                // vanilla gates this per EXPLODER, not per world: a fireball is incendiary, TNT never is
                // (1.8 EntityLargeFireball passes its mobGriefing flag as BOTH fire and blockDamage; 26.1
                // LargeFireball passes it as the fire arg). polyp has no gamerules, so the split lives here.
                .fire(ctx -> ctx.source() instanceof FireballEntity)
                .blockBreaking(BlockBreaking.builder()
                        .model(BlockBreaking.Model.RAY_MODERN)
                        .resistance(BlockBreaking.VANILLA_RESISTANCE)
                        .interaction(BlockBreaking.Interaction.DESTROY_WITH_DECAY)
                        .build())
                .build();
    }
}
