package io.github.term4.polyp.mechanics.damage.types.world;

import io.github.term4.polyp.mechanics.damage.DamageConfigResolver.DamageContext;
import io.github.term4.polyp.mechanics.damage.DamageProducers;
import io.github.term4.polyp.mechanics.damage.DamageSnapshot;
import io.github.term4.polyp.mechanics.damage.DamageSystem;
import io.github.term4.polyp.mechanics.damage.EnvironmentalDamageType;
import io.github.term4.polyp.mechanics.damage.types.VanillaTypes;
import io.github.term4.polyp.platform.SharedTeam;
import io.github.term4.polyp.util.BlockContact;
import io.github.term4.polyp.world.MechanicsWorld;
import net.kyori.adventure.key.Key;
import net.minestom.server.collision.BoundingBox;
import net.minestom.server.entity.Entity;
import net.minestom.server.entity.EntityType;
import net.minestom.server.entity.GameMode;
import net.minestom.server.entity.LivingEntity;
import net.minestom.server.entity.Player;

import java.util.concurrent.ThreadLocalRandom;
import java.util.function.Function;

/** Too many bodies in one spot ({@code minecraft:cramming}): how many push this one rides {@code detail} as an {@code Integer}. */
public final class CrammingDamage extends EnvironmentalDamageType {

    public static final Key KEY = Key.key("minecraft:cramming");
    public static final CrammingDamage INSTANCE = new CrammingDamage();

    private static final double REACH = 4;

    private CrammingDamage() {
        super(KEY, "Cramming", VanillaTypes.CRAMMING);
    }

    /** {@code amount} on one tick in {@code oneIn} while {@code max} or more others crowd the body ({@code maxEntityCramming}). */
    public static Function<DamageContext, Double> over(int max, int oneIn, double amount) {
        return ctx -> {
            Integer others = ctx.detail(Integer.class);
            return others != null && max > 0 && others >= max && ThreadLocalRandom.current().nextInt(oneIn) == 0 ? amount : 0.0;
        };
    }

    @Override
    public void tick(Entity entity, DamageSystem sys) {
        if (!(entity instanceof LivingEntity) || entity.getInstance() == null) return;
        if (!sys.typeEnabled(this, entity)) return;
        int others = others(entity);
        if (others > 0) DamageProducers.emit(sys, DamageSnapshot.of(entity, this).withDetail(others));
    }

    private static int others(Entity entity) {
        if (entity instanceof Player p && SharedTeam.wantsNoPush(p)) return 0;
        BoundingBox box = entity.getBoundingBox();
        int count = 0;
        for (Entity e : MechanicsWorld.of(entity).nearbyEntities(entity.getPosition(), REACH)) {
            if (e != entity && e.getVehicle() == null && pushable(e) && box.intersectEntity(entity.getPosition(), e)) count++;
        }
        return count;
    }

    private static boolean pushable(Entity e) {
        if (!(e instanceof LivingEntity living) || living.isDead() || BlockContact.climbing(e)) return false;
        if (e instanceof Player p) return p.getGameMode() != GameMode.SPECTATOR && !SharedTeam.wantsNoPush(p);
        return e.getEntityType() != EntityType.ARMOR_STAND && e.getEntityType() != EntityType.BAT;
    }
}
