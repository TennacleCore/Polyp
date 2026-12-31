package io.github.term4.polyp.entity;

import io.github.term4.polyp.MechanicsKeys;
import io.github.term4.polyp.Polyp;
import io.github.term4.polyp.Services;
import io.github.term4.polyp.config.FieldValue;
import io.github.term4.polyp.mechanics.damage.DamageSnapshot;
import io.github.term4.polyp.mechanics.damage.Hurtable;
import io.github.term4.polyp.mechanics.experience.ExperienceConfig;
import io.github.term4.polyp.mechanics.experience.ExperienceConfig.ExperienceContext;
import io.github.term4.polyp.mechanics.experience.Orbs;
import io.github.term4.polyp.platform.player.PolypPlayer;
import io.github.term4.polyp.tracking.motion.FluidFlow;
import io.github.term4.polyp.util.tick.TickScaler;
import io.github.term4.polyp.world.MechanicsWorld;
import net.kyori.adventure.key.Key;
import net.kyori.adventure.nbt.CompoundBinaryTag;
import net.minestom.server.collision.PhysicsResult;
import net.minestom.server.coordinate.Pos;
import net.minestom.server.coordinate.Vec;
import net.minestom.server.entity.Entity;
import net.minestom.server.entity.ExperienceOrb;
import net.minestom.server.entity.GameMode;
import net.minestom.server.entity.Player;
import net.minestom.server.entity.metadata.other.ExperienceOrbMeta;
import net.minestom.server.instance.Chunk;
import net.minestom.server.instance.block.Block;
import net.minestom.server.property.ServerProperties;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.concurrent.ThreadLocalRandom;

/** {@link ExperienceOrb} with vanilla's motion, merging, health and lifetime; {@link Orbs} is what differs between eras. */
public final class ExperienceOrbEntity extends ExperienceOrb implements PolypEntity, Hurtable {

    private static final Key KEY = Key.key("polyp:experience_orb");
    private static final double TPS = ServerProperties.SERVER_TICKS_PER_SECOND.get();
    private static final int[] SIZES = {2477, 1237, 617, 307, 149, 73, 37, 17, 7, 3};
    private static final int LIFETIME = 6000;
    private static final int SYNC_TICKS = 20;
    private static final double REACH = 8.0;
    private static final double GRAVITY = 0.03;
    private static final double DRAG = 0.98;
    private static final double WATER_DRAG = 0.99;
    private static final double FLOW_SCALE = 0.014;
    private static final double EYE = 0.425;
    private static final int MERGE_GROUPS = 40; // by entity id, so a big pile stays several orbs

    private int age;
    private int health = 5;
    private int count = 1;
    private @Nullable Player target;
    private @Nullable PhysicsResult lastPhysics;

    private ExperienceOrbEntity(int xp) {
        super((short) xp);
        ((ExperienceOrbMeta) getEntityMeta()).setValue(xp);
        setSynchronizationTicks(SYNC_TICKS);
        setTag(MechanicsWorld.ENTITY_COPY, () -> {
            ExperienceOrbEntity copy = new ExperienceOrbEntity(getExperienceCount());
            copy.velocity = velocity;
            copy.age = age;
            copy.health = health;
            copy.count = count;
            return copy;
        });
        setTag(MechanicsWorld.ENTITY_SAVE, () -> CompoundBinaryTag.builder().putString("id", KEY.asString())
                .putInt("xp", getExperienceCount()).putInt("age", age).putInt("health", health).putInt("count", count)
                .build());
    }

    /** The load-side reviver for {@code "polyp:experience_orb"} descriptors. */
    public static @NotNull ExperienceOrbEntity fromSave(@NotNull CompoundBinaryTag data) {
        ExperienceOrbEntity orb = new ExperienceOrbEntity(data.getInt("xp"));
        orb.age = data.getInt("age");
        orb.health = data.getInt("health");
        orb.count = data.getInt("count");
        return orb;
    }

    /** {@code awardWithDirection}: {@code xp} split into vanilla's orb sizes. {@code away} zero = every way. */
    public static void award(@NotNull MechanicsWorld world, @NotNull Pos pos, @NotNull Vec away, int xp) {
        while (xp > 0) {
            int size = 1;
            for (int s : SIZES) {
                if (xp >= s) {
                    size = s;
                    break;
                }
            }
            xp -= size;
            if (!joined(world, pos, size)) spawn(world, pos, away, size);
        }
    }

    /** One orb worth {@code xp}. */
    public static @NotNull ExperienceOrbEntity spawn(@NotNull MechanicsWorld world, @NotNull Pos pos, @NotNull Vec away, int xp) {
        ExperienceOrbEntity orb = new ExperienceOrbEntity(xp);
        var random = ThreadLocalRandom.current();
        Vec motion = new Vec(random.nextDouble() * 0.4 - 0.2, random.nextDouble() * 0.4, random.nextDouble() * 0.4 - 0.2);
        if (away.dot(motion) < 0) motion = motion.neg();
        orb.velocity = motion.mul(TPS);
        Pos at = away.isZero() ? pos : pos.add(away.normalize().mul(orb.getBoundingBox().width() / 2));
        world.spawn(orb, at.withView(random.nextFloat() * 360f, 0f));
        return orb;
    }

    private static boolean joined(MechanicsWorld world, Pos pos, int xp) {
        int group = ThreadLocalRandom.current().nextInt(MERGE_GROUPS);
        for (Entity e : world.nearbyEntities(pos, 1.5)) {
            if (e instanceof ExperienceOrbEntity orb && orb.orbs().merges() && orb.accepts(group, xp)
                    && orb.within(pos.sub(0, 0.25, 0), 0.75)) {
                orb.count++;
                orb.age = 0;
                return true;
            }
        }
        return false;
    }

    private boolean accepts(int group, int xp) {
        return !isRemoved() && (getEntityId() - group) % MERGE_GROUPS == 0 && getExperienceCount() == xp;
    }

    private boolean within(Pos pos, double reach) {
        Pos own = getPosition();
        return Math.abs(own.x() - pos.x()) < reach && Math.abs(own.y() - pos.y()) < reach && Math.abs(own.z() - pos.z()) < reach;
    }

    /** One of its merged orbs is picked up; false once that was the last. */
    public boolean take() { return --count > 0; }

    private Orbs orbs() {
        ExperienceConfig cfg = Polyp.getInstance().profiles().resolve(this, MechanicsKeys.EXPERIENCE);
        return cfg == null ? Orbs.VANILLA_1_8
                : FieldValue.resolve(cfg.orbs, new ExperienceContext(this, 0), Orbs.VANILLA_1_8);
    }

    // hurtServer: no armor, no invulnerability window, and the health truncates
    @Override
    public boolean hurt(DamageSnapshot snap, Services services) {
        if (isRemoved()) return false;
        health = (int) (health - (snap.amount() != null ? snap.amount() : 0f));
        if (health <= 0) remove();
        return true;
    }

    @Override
    public void tick(long time) {
        if (!MechanicsWorld.ownsCurrentTick(this)) return;
        if (PolypEntity.outOfWorld(this) || age++ >= TickScaler.duration(this, LIFETIME, KEY)) {
            remove();
            return;
        }
        super.tick(time);
    }

    // as DroppedItemEntity: an externally ticked entity in the global dispatcher double-ticks
    @Override
    protected void refreshCurrentChunk(@NotNull Chunk chunk) {
        if (MechanicsWorld.externallyTicked(this)) {
            currentChunk = chunk;
            return;
        }
        super.refreshCurrentChunk(chunk);
    }

    @Override
    public boolean hasPredictableViewers() {
        return super.hasPredictableViewers() && !PolypPlayer.viewersDelayed(this);
    }

    @Override
    public void update(long time) {}

    @Override
    protected void movementTick() {
        if (getInstance() == null) return;
        MechanicsWorld world = MechanicsWorld.of(this);
        Orbs orbs = orbs();
        if (orbs.merges() && getAliveTicks() % 20 == 1) merge(world);

        Pos pos = getPosition();
        Vec motion = follow(world, orbs, pos, fluids(world, orbs, pos, velocity.div(TPS)));
        PhysicsResult moved = world.sweep(getBoundingBox(), pos, motion, lastPhysics, false);
        lastPhysics = moved;
        if (!world.isChunkLoaded(moved.newPosition())) return;
        onGround = moved.isOnGround();
        velocity = settle(world, orbs, motion, moved).mul(TPS);
        refreshPosition(moved.newPosition(), true, false); // a client flies its own orbs between syncs
    }

    private Vec fluids(MechanicsWorld world, Orbs orbs, Pos pos, Vec motion) {
        Block at = world.getBlock(pos, Block.Getter.Condition.TYPE);
        if (at.compare(Block.LAVA)) {
            var random = ThreadLocalRandom.current();
            return TickScaler.fromClientVelocity(this, new Vec((random.nextFloat() - random.nextFloat()) * 0.2, 0.2,
                    (random.nextFloat() - random.nextFloat()) * 0.2));
        }
        if (at.compare(Block.WATER)) {
            motion = motion.add(FluidFlow.itemLegacyFlow(world, pos, getBoundingBox()).mul(TickScaler.impulse(this, FLOW_SCALE)));
        }
        if (orbs.floats() && world.getBlock(pos.add(0, EYE, 0), Block.Getter.Condition.TYPE).compare(Block.WATER)) {
            double drag = TickScaler.dragPerTick(this, WATER_DRAG);
            return new Vec(motion.x() * drag, Math.min(motion.y() + TickScaler.impulse(this, 5.0E-4), 0.06), motion.z() * drag);
        }
        return motion.sub(0, TickScaler.gravityPerTick(this, GRAVITY), 0);
    }

    private Vec follow(MechanicsWorld world, Orbs orbs, Pos pos, Vec motion) {
        if (!followable(target, pos)) target = nearest(world, pos);
        if (target == null) return motion;
        Vec toward = target.getPosition().add(0, target.getEyeHeight() * orbs.aim(), 0).sub(pos).asVec();
        double pull = 1.0 - toward.length() / REACH;
        return pull <= 0 || toward.isZero() ? motion
                : motion.add(toward.normalize().mul(TickScaler.impulse(this, pull * pull * 0.1)));
    }

    private static @Nullable Player nearest(MechanicsWorld world, Pos pos) {
        Player[] best = new Player[1];
        world.forEachMemberWithin(pos, REACH, p -> {
            if (followable(p, pos) && (best[0] == null || p.getDistanceSquared(pos) < best[0].getDistanceSquared(pos))) best[0] = p;
        });
        return best[0];
    }

    private static boolean followable(@Nullable Player p, Pos pos) {
        return p != null && !p.isRemoved() && !p.isDead() && p.getGameMode() != GameMode.SPECTATOR
                && p.getDistanceSquared(pos) <= REACH * REACH;
    }

    private Vec settle(MechanicsWorld world, Orbs orbs, Vec motion, PhysicsResult moved) {
        double drag = DRAG;
        if (onGround) {
            Pos at = moved.newPosition();
            drag *= world.getBlock(at.sub(0, 0.999999, 0), Block.Getter.Condition.TYPE).registry().friction();
        }
        drag = TickScaler.dragPerTick(this, drag);
        Vec left = moved.newVelocity().mul(drag, onGround ? 1.0 : drag, drag);
        return onGround && motion.y() < -GRAVITY ? left.withY(-motion.y() * orbs.bounce()) : left;
    }

    private void merge(MechanicsWorld world) {
        for (Entity e : world.nearbyEntities(getPosition(), 2.0)) {
            if (e == this || !(e instanceof ExperienceOrbEntity orb) || !orb.accepts(getEntityId(), getExperienceCount())
                    || !orb.within(getPosition(), 1.0)) continue;
            count += orb.count;
            age = Math.min(age, orb.age);
            orb.remove();
        }
    }
}
