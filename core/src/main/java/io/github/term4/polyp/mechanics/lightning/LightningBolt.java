package io.github.term4.polyp.mechanics.lightning;

import io.github.term4.polyp.MechanicsKeys;
import io.github.term4.polyp.Polyp;
import io.github.term4.polyp.Services;
import io.github.term4.polyp.api.event.lightning.LightningHitEvent;
import io.github.term4.polyp.api.event.lightning.LightningStrikeEvent;
import io.github.term4.polyp.config.FieldValue;
import io.github.term4.polyp.entity.PolypEntity;
import io.github.term4.polyp.mechanics.damage.DamageSnapshot;
import io.github.term4.polyp.mechanics.damage.types.burning.Ignite;
import io.github.term4.polyp.mechanics.damage.types.lightning.LightningBoltDamage;
import io.github.term4.polyp.mechanics.lightning.LightningConfig.LightningContext;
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
import net.minestom.server.event.EventDispatcher;
import net.minestom.server.instance.block.Block;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.concurrent.ThreadLocalRandom;

/** Vanilla's bolt, the same in 1.8 and 26; the client draws it and plays its thunder. */
public class LightningBolt extends PolypEntity.Base {

    public enum Cause { CHANNELING, API }

    private final LightningConfig config;
    private final @Nullable Entity cause;
    private final Cause reason;
    private final LightningBehavior behavior;
    private final boolean fire;
    private final int extraFires;
    private final double reach;
    private final double height;
    private int life = 2;
    private int flashes;

    /** Spawned as is: {@link #summon} is the path that honors {@code enabled} and the strike event. */
    public LightningBolt(LightningConfig config, @Nullable Entity cause, Cause reason) {
        super(EntityType.LIGHTNING_BOLT);
        this.config = config;
        this.cause = cause;
        this.reason = reason;
        LightningContext ctx = context(null);
        this.behavior = FieldValue.resolve(config.behavior, ctx, LightningBehavior.VANILLA);
        this.fire = FieldValue.resolve(config.fire, ctx, true);
        this.extraFires = FieldValue.resolve(config.extraFires, ctx, 4);
        this.reach = FieldValue.resolve(config.reach, ctx, 3.0);
        this.height = FieldValue.resolve(config.height, ctx, 6.0);
        this.flashes = FieldValue.resolve(config.flashes, ctx, ThreadLocalRandom.current().nextInt(3) + 1);
        setNoGravity(true);
        hasPhysics = false;
    }

    /** A bolt under {@code world}'s lightning rules, or null when they or a listener refuse it. */
    public static @Nullable LightningBolt summon(MechanicsWorld world, Point at, @Nullable Entity cause, Cause reason) {
        LightningConfig config = Polyp.getInstance().isInitialized()
                ? Polyp.getInstance().profiles().resolveWorld(world, MechanicsKeys.LIGHTNING) : null;
        LightningBolt bolt = new LightningBolt(config != null ? config : LightningConfig.builder().build(), cause, reason);
        if (!FieldValue.resolve(config != null ? config.enabled : null, bolt.context(null), true)) return null;
        LightningStrikeEvent event = new LightningStrikeEvent(bolt, world, at.asPos());
        EventDispatcher.call(event);
        if (event.isCancelled()) return null;
        world.spawn(bolt, at.asPos());
        return bolt;
    }

    /** Who called it down, or null for none. */
    public @Nullable Entity cause() { return cause; }

    public Cause reason() { return reason; }

    public LightningConfig config() { return config; }

    public LightningContext context(@Nullable Entity target) { return new LightningContext(this, target); }

    @Override
    public void update(long time) {
        if (life == 2) {
            if (fire) spawnFire(extraFires);
            behavior.onStrike(this);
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
                if (fire) spawnFire(0);
            }
        }
        if (life >= 0) strike();
    }

    private void strike() {
        Pos at = getPosition();
        for (Entity e : List.copyOf(MechanicsWorld.of(this).nearbyEntities(at, reach + height + 4))) {
            if (e == this || e.isRemoved() || !touches(e, at)) continue;
            if (e instanceof LivingEntity le && le.isDead()) continue;
            if (e instanceof Player p && p.getGameMode() == GameMode.SPECTATOR) continue;
            if (!WorldPolicy.canAffect(this, e) || !behavior.affects(this, e)) continue;
            hit(e);
            if (isRemoved()) return;
        }
    }

    private boolean touches(Entity e, Pos at) {
        Pos p = e.getPosition();
        var bb = e.getBoundingBox();
        return p.x() + bb.relativeEnd().x() > at.x() - reach && p.x() + bb.relativeStart().x() < at.x() + reach
                && p.y() + bb.relativeEnd().y() > at.y() - reach && p.y() + bb.relativeStart().y() < at.y() + height + reach
                && p.z() + bb.relativeEnd().z() > at.z() - reach && p.z() + bb.relativeStart().z() < at.z() + reach;
    }

    private void hit(Entity e) {
        LightningContext ctx = context(e);
        LightningHitEvent event = new LightningHitEvent(this, e,
                FieldValue.resolve(config.damage, ctx, 5.0f), FieldValue.resolve(config.fireTicks, ctx, 160));
        EventDispatcher.call(event);
        if (event.isCancelled()) return;
        if (e instanceof LivingEntity le && event.fireTicks() > 0) {
            if (le.getFireTicks() > 0) le.setFireTicks(le.getFireTicks() + 1);
            else Ignite.ignite(le, event.fireTicks(), LightningBoltDamage.KEY);
        }
        Services s = Polyp.getInstance().isInitialized() ? Polyp.getInstance().services() : null;
        if (s != null && s.damage() != null && e instanceof LivingEntity && event.damage() > 0) {
            s.damage().apply(DamageSnapshot.of(e, LightningBoltDamage.INSTANCE)
                    .withPoint(getPosition()).withDetail(this).withAmount(event.damage()));
        }
        behavior.onHit(this, e);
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
