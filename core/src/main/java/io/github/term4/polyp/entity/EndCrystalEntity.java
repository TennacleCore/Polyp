package io.github.term4.polyp.entity;

import io.github.term4.polyp.Services;
import io.github.term4.polyp.mechanics.attribute.defense.ProtectionCategory;
import io.github.term4.polyp.mechanics.damage.DamageSnapshot;
import io.github.term4.polyp.mechanics.damage.Hurtable;
import io.github.term4.polyp.mechanics.explosion.Blast;
import io.github.term4.polyp.mechanics.explosion.ExplosionSystem;
import io.github.term4.polyp.world.MechanicsWorld;
import net.minestom.server.entity.Entity;
import net.minestom.server.entity.EntityType;
import net.minestom.server.entity.metadata.other.EndCrystalMeta;
import net.minestom.server.instance.block.Block;
import org.jetbrains.annotations.Nullable;

import java.util.function.Predicate;

/** A placed end crystal: any hit breaks it, and one that isn't a blast detonates it at power 6. */
public final class EndCrystalEntity extends PolypEntity.Base implements Hurtable {

    /**
     * @param blast       null = the scope's explosion config
     * @param blastsChain a blast that breaks it sets off its own
     */
    public record Rules(Predicate<Block> base, float power, @Nullable Blast blast, boolean blastsChain) {}

    public static final Rules VANILLA = new Rules(b -> b.compare(Block.OBSIDIAN) || b.compare(Block.BEDROCK), 6.0F, null, false);

    private final Rules rules;
    private @Nullable Entity breaker;
    private boolean broken;

    public EndCrystalEntity() { this(VANILLA); }

    public EndCrystalEntity(Rules rules) {
        super(EntityType.END_CRYSTAL);
        this.rules = rules;
        setNoGravity(true);
        ((EndCrystalMeta) getEntityMeta()).setShowingBottom(false);
    }

    public Rules rules() { return rules; }

    /** Who broke it, for kill credit; null until then, or for a sourceless hit. */
    public @Nullable Entity breaker() { return breaker; }

    // EndCrystal.hurtServer: a blast removes it without a second explosion
    @Override public boolean fireImmune() { return true; }

    @Override
    public boolean hurt(DamageSnapshot snap, Services services) {
        if (broken || isRemoved()) return true;
        broken = true;
        breaker = snap.source();
        boolean blast = snap.type().protectionCategories().contains(ProtectionCategory.EXPLOSION);
        ExplosionSystem explosion = services.explosion();
        if ((!blast || rules.blastsChain()) && explosion != null) {
            if (rules.blast() != null) explosion.explode(MechanicsWorld.of(this), getPosition(), rules.power(), this, null, rules.blast());
            else explosion.explode(MechanicsWorld.of(this), getPosition(), rules.power(), this, null);
        }
        remove();
        return true;
    }
}
