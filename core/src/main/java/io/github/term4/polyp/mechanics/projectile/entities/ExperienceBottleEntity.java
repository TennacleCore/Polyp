package io.github.term4.polyp.mechanics.projectile.entities;

import io.github.term4.polyp.MechanicsKeys;
import io.github.term4.polyp.Polyp;
import io.github.term4.polyp.config.FieldValue;
import io.github.term4.polyp.entity.ExperienceOrbEntity;
import io.github.term4.polyp.mechanics.experience.ExperienceConfig;
import io.github.term4.polyp.mechanics.experience.ExperienceConfig.ExperienceContext;
import io.github.term4.polyp.mechanics.experience.Orbs;
import io.github.term4.polyp.mechanics.projectile.ProjectileSnapshot;
import io.github.term4.polyp.mechanics.projectile.types.ProjectileTypeConfig;
import io.github.term4.polyp.world.MechanicsWorld;
import net.minestom.server.coordinate.Pos;
import net.minestom.server.coordinate.Vec;
import net.minestom.server.entity.Entity;
import net.minestom.server.entity.EntityType;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.concurrent.ThreadLocalRandom;

/** {@code ThrownExperienceBottle}: 3 to 11 points of orbs where it breaks. */
public class ExperienceBottleEntity extends ManagedProjectile {

    private static final int COLOR = -13083194;

    public ExperienceBottleEntity(@Nullable Entity shooter, @NotNull EntityType entityType,
                                  ProjectileSnapshot snap, ProjectileTypeConfig effectiveConfig) {
        super(shooter, entityType, snap, effectiveConfig);
    }

    @Override
    protected void onImpact(@Nullable Entity hitEntity) {
        if (getInstance() == null) return;
        SplashPotionEntity.breakGlass(this, getPosition(), SplashPotionEntity.SPLASH_LEVEL_EVENT, COLOR, 0);
        var random = ThreadLocalRandom.current();
        int xp = 3 + random.nextInt(5) + random.nextInt(5);
        Pos hit = impactPosition();
        boolean directed = directed();
        ExperienceOrbEntity.award(MechanicsWorld.of(this), directed && hit != null ? hit : getPosition(),
                directed ? away(hitEntity) : Vec.ZERO, xp);
    }

    private Vec away(@Nullable Entity hitEntity) {
        return hitEntity == null && impactFace() != null ? impactFace().toDirection().vec() : velocityBt.neg();
    }

    private boolean directed() {
        ExperienceConfig cfg = Polyp.getInstance().profiles().resolve(this, MechanicsKeys.EXPERIENCE);
        return cfg != null && FieldValue.resolve(cfg.orbs, new ExperienceContext(this, 0), Orbs.VANILLA_1_8).directed();
    }
}
