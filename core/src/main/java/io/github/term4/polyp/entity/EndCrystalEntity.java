package io.github.term4.polyp.entity;

import io.github.term4.polyp.Services;
import io.github.term4.polyp.mechanics.attribute.defense.ProtectionCategory;
import io.github.term4.polyp.mechanics.damage.DamageSnapshot;
import io.github.term4.polyp.mechanics.damage.Hurtable;
import io.github.term4.polyp.mechanics.explosion.ExplosionSystem;
import io.github.term4.polyp.world.MechanicsWorld;
import net.minestom.server.entity.Entity;
import net.minestom.server.entity.EntityType;
import net.minestom.server.entity.metadata.other.EndCrystalMeta;
import org.jetbrains.annotations.Nullable;

/** A placed end crystal: any hit breaks it, and one that isn't a blast detonates it at power 6. */
public final class EndCrystalEntity extends PolypEntity.Base implements Hurtable {

    public static final float POWER = 6.0F;

    private @Nullable Entity breaker;
    private boolean broken;

    public EndCrystalEntity() {
        super(EntityType.END_CRYSTAL);
        setNoGravity(true);
        ((EndCrystalMeta) getEntityMeta()).setShowingBottom(false);
    }

    /** Who broke it, for kill credit; null until then, or for a sourceless hit. */
    public @Nullable Entity breaker() { return breaker; }

    // EndCrystal.hurtServer: a blast removes it without a second explosion
    @Override
    public boolean hurt(DamageSnapshot snap, Services services) {
        if (broken || isRemoved()) return true;
        broken = true;
        breaker = snap.source();
        boolean blast = snap.type().protectionCategories().contains(ProtectionCategory.EXPLOSION);
        ExplosionSystem explosion = services.explosion();
        if (!blast && explosion != null) explosion.explode(MechanicsWorld.of(this), getPosition(), POWER, this, null);
        remove();
        return true;
    }
}
