package io.github.term4.polyp.mechanics.damage.types.bush;

import io.github.term4.polyp.mechanics.damage.DamageConfigResolver.DamageContext;
import io.github.term4.polyp.mechanics.damage.DamageProducers;
import io.github.term4.polyp.mechanics.damage.DamageSnapshot;
import io.github.term4.polyp.mechanics.damage.DamageSystem;
import io.github.term4.polyp.mechanics.damage.EnvironmentalDamageType;
import io.github.term4.polyp.mechanics.damage.types.VanillaTypes;
import io.github.term4.polyp.tracking.motion.MotionTracker;
import io.github.term4.polyp.util.BlockContact;
import net.kyori.adventure.key.Key;
import net.minestom.server.coordinate.Pos;
import net.minestom.server.coordinate.Vec;
import net.minestom.server.entity.Entity;
import net.minestom.server.entity.EntityType;
import net.minestom.server.entity.LivingEntity;
import net.minestom.server.instance.block.Block;
import net.minestom.server.tag.Tag;

import java.util.function.Function;

/** Moving through a grown sweet berry bush ({@code minecraft:sweet_berry_bush}); the tick's move rides {@code detail}. */
public final class SweetBerryDamage extends EnvironmentalDamageType {

    public static final Key KEY = Key.key("minecraft:sweet_berry_bush");
    public static final SweetBerryDamage INSTANCE = new SweetBerryDamage();

    private static final Tag<Seen> SEEN = Tag.Transient("polyp:berry-seen");

    private record Seen(Pos at, long tick) {}

    private SweetBerryDamage() {
        super(KEY, "Sweet berry bush", VanillaTypes.SWEET_BERRY_BUSH);
    }

    /** {@code amount} once the body moved {@code min} along x or z. */
    public static Function<DamageContext, Double> moving(double min, double amount) {
        return ctx -> {
            Vec move = ctx.detail(Vec.class);
            return move != null && Math.max(Math.abs(move.x()), Math.abs(move.z())) >= min ? amount : 0.0;
        };
    }

    @Override
    public void tick(Entity entity, DamageSystem sys) {
        if (!(entity instanceof LivingEntity) || entity.getEntityType() == EntityType.FOX || entity.getEntityType() == EntityType.BEE) return;
        if (!BlockContact.touching(entity, b -> b.compare(Block.SWEET_BERRY_BUSH) && !"0".equals(b.getProperty("age")))) return;
        Pos at = entity.getPosition();
        long now = entity.getAliveTicks();
        Seen last = entity.getTag(SEEN);
        entity.setTag(SEEN, new Seen(at, now));
        // a client that stops sends nothing, so its last delta goes stale
        Vec move = last != null && last.tick() == now - 1 ? at.sub(last.at()).asVec() : MotionTracker.positionDelta(entity);
        DamageProducers.emit(sys, DamageSnapshot.of(entity, this).withDetail(move));
    }
}
