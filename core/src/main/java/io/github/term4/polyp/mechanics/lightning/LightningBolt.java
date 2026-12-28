package io.github.term4.polyp.mechanics.lightning;

import io.github.term4.polyp.Polyp;
import io.github.term4.polyp.Services;
import io.github.term4.polyp.entity.PolypEntity;
import io.github.term4.polyp.mechanics.damage.DamageSnapshot;
import io.github.term4.polyp.mechanics.damage.types.burning.Ignite;
import io.github.term4.polyp.mechanics.damage.types.lightning.LightningBoltDamage;
import io.github.term4.polyp.world.MechanicsWorld;
import io.github.term4.polyp.world.WorldPolicy;
import net.minestom.server.coordinate.Point;
import net.minestom.server.coordinate.Pos;
import net.minestom.server.coordinate.Vec;
import net.minestom.server.entity.Entity;
import net.minestom.server.entity.EntityType;
import net.minestom.server.entity.GameMode;
import net.minestom.server.entity.LivingEntity;
import net.minestom.server.entity.Player;
import net.minestom.server.instance.block.Block;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.concurrent.ThreadLocalRandom;

/** Vanilla's bolt, the same in 1.8 and 26; the client draws it and plays its thunder. */
public class LightningBolt extends PolypEntity.Base {

    private final LightningConfig config;
    private final @Nullable Entity cause;
    private int life = 2;
    private int flashes;

    public LightningBolt(LightningConfig config, @Nullable Entity cause) {
        super(EntityType.LIGHTNING_BOLT);
        this.config = config;
        this.cause = cause;
        this.flashes = config.behavior().flashes(this);
        setNoGravity(true);
        hasPhysics = false;
    }

    /** Who called it down, or null for weather. */
    public @Nullable Entity cause() { return cause; }

    public LightningConfig config() { return config; }

    @Override
    public void update(long time) {
        if (life == 2) {
            if (config.fire()) spawnFire(config.extraFires());
            config.behavior().onStrike(this);
        }
        life--;
        if (life < 0) {
            if (flashes <= 0) {
                remove();
                return;
            }
            if (life < -ThreadLocalRandom.current().nextInt(10)) {
                flashes--;
                life = 1;
                if (config.fire()) spawnFire(0);
            }
        }
        if (life >= 0) strike();
    }

    private void strike() {
        Pos at = getPosition();
        double r = config.reach();
        for (Entity e : List.copyOf(MechanicsWorld.of(this).nearbyEntities(at, r + config.height() + 4))) {
            if (e == this || e.isRemoved() || !touches(e, at, r)) continue;
            if (e instanceof LivingEntity le && le.isDead()) continue;
            if (e instanceof Player p && p.getGameMode() == GameMode.SPECTATOR) continue;
            if (!WorldPolicy.canAffect(this, e) || !config.behavior().affects(this, e)) continue;
            hit(e);
            if (isRemoved()) return;
        }
    }

    private boolean touches(Entity e, Pos at, double r) {
        Pos p = e.getPosition();
        var bb = e.getBoundingBox();
        return p.x() + bb.relativeEnd().x() > at.x() - r && p.x() + bb.relativeStart().x() < at.x() + r
                && p.y() + bb.relativeEnd().y() > at.y() - r && p.y() + bb.relativeStart().y() < at.y() + config.height() + r
                && p.z() + bb.relativeEnd().z() > at.z() - r && p.z() + bb.relativeStart().z() < at.z() + r;
    }

    private void hit(Entity e) {
        if (e instanceof LivingEntity le) {
            if (le.getFireTicks() > 0) le.setFireTicks(le.getFireTicks() + 1);
            else Ignite.ignite(le, config.fireTicks(), LightningBoltDamage.KEY);
        }
        Services s = Polyp.getInstance().isInitialized() ? Polyp.getInstance().services() : null;
        if (s != null && s.damage() != null && e instanceof LivingEntity && config.damage() > 0) {
            s.damage().apply(DamageSnapshot.of(e, LightningBoltDamage.INSTANCE)
                    .withPoint(getPosition()).withDetail(this).withAmount(config.damage()));
        }
        config.behavior().onHit(this, e);
    }

    private void spawnFire(int extra) {
        MechanicsWorld world = MechanicsWorld.of(this);
        Pos at = getPosition();
        Vec cell = new Vec(at.blockX(), at.blockY(), at.blockZ());
        ignite(world, cell);
        ThreadLocalRandom r = ThreadLocalRandom.current();
        for (int i = 0; i < extra; i++) ignite(world, cell.add(r.nextInt(3) - 1, r.nextInt(3) - 1, r.nextInt(3) - 1));
    }

    // a solid floor stands in for fire's canSurvive; a flammable wall beside open air is not read
    private static void ignite(MechanicsWorld world, Point cell) {
        if (!world.getBlock(cell).air() || !world.getBlock(cell.sub(0, 1, 0)).solid()) return;
        world.setBlock(cell, Block.FIRE);
        world.applyPhysics(cell);
    }
}
