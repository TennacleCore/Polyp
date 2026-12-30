package io.github.term4.polyp.entity;

import io.github.term4.polyp.MechanicsKeys;
import io.github.term4.polyp.Polyp;
import io.github.term4.polyp.Services;
import io.github.term4.polyp.api.event.explosion.TntMinecartPrimeEvent;
import io.github.term4.polyp.config.FieldValue;
import io.github.term4.polyp.fx.Fx;
import io.github.term4.polyp.fx.FxContext;
import io.github.term4.polyp.mechanics.damage.DamageSnapshot;
import io.github.term4.polyp.mechanics.damage.Hurtable;
import io.github.term4.polyp.mechanics.attribute.defense.ProtectionCategory;
import io.github.term4.polyp.mechanics.explosion.ExplosionSystem;
import io.github.term4.polyp.mechanics.mobs.path.Blocks;
import io.github.term4.polyp.mechanics.projectile.entities.ProjectileEntity;
import io.github.term4.polyp.tracking.motion.FluidFlow;
import io.github.term4.polyp.util.BlockContact;
import io.github.term4.polyp.util.tick.TickScaler;
import io.github.term4.polyp.vri.VriConfig;
import io.github.term4.polyp.world.EntitySync;
import io.github.term4.polyp.world.MechanicsWorld;
import io.github.term4.polyp.world.WorldPolicy;
import net.kyori.adventure.nbt.CompoundBinaryTag;
import net.kyori.adventure.text.Component;
import net.minestom.server.collision.BoundingBox;
import net.minestom.server.collision.PhysicsResult;
import net.minestom.server.component.DataComponents;
import net.minestom.server.coordinate.BlockVec;
import net.minestom.server.coordinate.Point;
import net.minestom.server.coordinate.Pos;
import net.minestom.server.coordinate.Vec;
import net.minestom.server.entity.Entity;
import net.minestom.server.entity.EntityType;
import net.minestom.server.entity.GameMode;
import net.minestom.server.entity.LivingEntity;
import net.minestom.server.entity.Player;
import net.minestom.server.entity.metadata.minecart.TntMinecartMeta;
import net.minestom.server.entity.metadata.projectile.AbstractArrowMeta;
import net.minestom.server.event.EventDispatcher;
import net.minestom.server.instance.block.Block;
import net.minestom.server.item.ItemStack;
import net.minestom.server.item.Material;
import net.minestom.server.network.packet.server.play.EntityPositionSyncPacket;
import net.minestom.server.network.packet.server.play.EntityStatusPacket;
import net.minestom.server.network.packet.server.play.data.PositionPath;
import org.jetbrains.annotations.ApiStatus;
import org.jetbrains.annotations.Nullable;

import java.util.concurrent.ThreadLocalRandom;

/** A TNT minecart on either era's shared track rules (26's {@code OldMinecartBehavior}); what differs is {@link Rules}. */
public final class TntMinecart extends PolypEntity.Base implements Hurtable, Lit {

    /**
     * @param speedPower  power added per block a tick, rolled 0 to 1.5 times it
     * @param waterSlows  water halves the top speed and drags
     * @param fallsLast   the tick it lands on counts to the fall
     * @param pushReach   how far past its box a body still pushes it
     */
    public record Rules(int fuseTicks, float power, float speedPower, Breakage breakage, boolean waterSlows,
                        boolean fallsLast, double pushReach) {}

    /** What a hit does, its damage already added. */
    @FunctionalInterface
    public interface Breakage {

        void hit(TntMinecart cart, DamageSnapshot hit, boolean creative);

        /** 1.8: broken by fire, a blast or on the move it goes off at once, else it drops as a cart and a TNT block. */
        Breakage LEGACY = (cart, hit, creative) -> {
            if (creative ? cart.getCustomName() == null : cart.damage <= BREAKS_OVER) {
                if (creative) cart.remove();
                return;
            }
            if (burnsOrBlasts(hit) || cart.speedSquared() >= MOVING) cart.explode(hit.source(), cart.speedSquared());
            else cart.breakInto(ItemStack.of(Material.TNT), cart.named(Material.MINECART));
        };

        /** 26: fire or a blast lights it whatever its damage, on a short random fuse; else it drops as itself. */
        Breakage MODERN = (cart, hit, creative) -> {
            boolean ignites = hit.detail() instanceof ProjectileEntity shot ? shot.isOnFire() : burnsOrBlasts(hit);
            if (!ignites && creative) {
                cart.remove();
            } else if (ignites || cart.damage > BREAKS_OVER) {
                var random = ThreadLocalRandom.current();
                if (ignites || cart.speedSquared() >= MOVING) {
                    cart.prime(hit.source(), TntMinecartPrimeEvent.Cause.DAMAGE, random.nextInt(20) + random.nextInt(20));
                } else {
                    cart.breakInto(cart.named(Material.TNT_MINECART));
                }
            }
        };

        private static boolean burnsOrBlasts(DamageSnapshot hit) {
            var categories = hit.type().protectionCategories();
            return categories.contains(ProtectionCategory.FIRE) || categories.contains(ProtectionCategory.EXPLOSION);
        }
    }

    public static final Rules LEGACY = new Rules(80, 4.0f, 1.0f, Breakage.LEGACY, false, false, 0.2);
    public static final Rules MODERN = new Rules(80, 4.0f, 1.0f, Breakage.MODERN, true, true, 0.0);

    private static final float BREAKS_OVER = 40f;
    private static final double MOVING = 0.01f; // squared
    private static final double EXPLODING_FALL = 3.0;
    private static final double MAX_SPEED = 0.4;
    private static final int SYNC_INTERVAL = 3;
    private static final byte PRIMED_STATUS = 70, PRIMED_STATUS_OLD = 10; // a client ignores the other's

    private @Nullable Rules rules;
    private @Nullable Entity igniter;
    private int fuse = -1;
    private Vec motion = Vec.ZERO; // b/t
    private float damage;
    private int hurtTicks;
    private double fall;
    private boolean flipped;
    private boolean hitWall;
    private boolean spent;
    private int sinceStep;
    private @Nullable Pos syncedAt;

    /** On its world's rules. */
    public TntMinecart() { this(null); }

    public TntMinecart(@Nullable Rules rules) {
        super(EntityType.TNT_MINECART);
        this.rules = rules;
        setTag(MechanicsWorld.ENTITY_COPY, () -> {
            TntMinecart copy = new TntMinecart(this.rules);
            copy.fuse = fuse;
            copy.igniter = igniter;
            copy.motion = motion;
            copy.damage = damage;
            copy.setCustomName(getCustomName());
            return copy;
        });
        setTag(MechanicsWorld.ENTITY_SAVE, () -> CompoundBinaryTag.builder().putString("id", "polyp:tnt_minecart")
                .putInt("fuse", fuse)
                .putDouble("vx", motion.x()).putDouble("vy", motion.y()).putDouble("vz", motion.z())
                .build());
        setTag(ProjectileEntity.PROJECTILE_COLLIDABLE, true);
        setSynchronizationTicks(Integer.MAX_VALUE);
        EntitySync.clearSeeded(this);
    }

    /** The load-side reviver for {@code "polyp:tnt_minecart"} descriptors. */
    public static TntMinecart fromSave(CompoundBinaryTag data) {
        TntMinecart cart = new TntMinecart();
        cart.fuse = data.getInt("fuse", -1);
        cart.motion = new Vec(data.getDouble("vx"), data.getDouble("vy"), data.getDouble("vz"));
        return cart;
    }

    /** On the rail at {@code cell}, as the item places it. */
    public static TntMinecart place(MechanicsWorld world, Point cell, @Nullable Rules rules, @Nullable Component name) {
        TntMinecart cart = new TntMinecart(rules);
        cart.setCustomName(name);
        double lift = Track.of(world.getBlock(cell)).slope() ? 0.5 : 0.0;
        world.spawn(cart, new Pos(cell.blockX() + 0.5, cell.blockY() + Track.HEIGHT + lift, cell.blockZ() + 0.5));
        return cart;
    }

    public Rules rules() {
        if (rules == null && getInstance() != null) {
            VriConfig vri = Polyp.getInstance().profiles().resolve(this, MechanicsKeys.VRI);
            rules = FieldValue.resolve(vri != null ? vri.tntMinecartRules : null, new VriConfig.VriContext(this), MODERN);
        }
        return rules != null ? rules : MODERN;
    }

    @Override public @Nullable Entity igniter() { return igniter; }

    public boolean primed() { return fuse >= 0; }

    /** Ticks left, or -1 unlit. */
    public int fuse() { return fuse; }

    /** A replay twin never detonates. */
    public void sterilize() { spent = true; }

    /** Starts the rules' fuse; false when already lit or refused. */
    public boolean prime(@Nullable Entity igniter) {
        return prime(igniter, TntMinecartPrimeEvent.Cause.API, rules().fuseTicks());
    }

    private boolean prime(@Nullable Entity by, TntMinecartPrimeEvent.Cause cause, int ticks) {
        if (primed() || spent) return false;
        TntMinecartPrimeEvent event = new TntMinecartPrimeEvent(this, by, cause, ticks);
        EventDispatcher.call(event);
        if (event.isCancelled()) return false;
        fuse = Math.max(0, event.fuseTicks());
        igniter = by;
        sendPacketToViewersAndSelf(new EntityStatusPacket(getEntityId(), PRIMED_STATUS));
        sendPacketToViewersAndSelf(new EntityStatusPacket(getEntityId(), PRIMED_STATUS_OLD));
        Fx.play(Polyp.getInstance().services(), Fx.TNT_PRIME, FxContext.of(this));
        return true;
    }

    private void explode(@Nullable Entity by, double speedSquared) {
        if (spent) return;
        spent = true;
        if (igniter == null) igniter = by;
        double speed = Math.min(Math.sqrt(speedSquared), 5.0);
        float power = (float) (rules().power() + rules().speedPower() * ThreadLocalRandom.current().nextDouble() * 1.5 * speed);
        ExplosionSystem explosion = Polyp.getInstance().services().explosion();
        if (explosion != null) explosion.explode(MechanicsWorld.of(this), getPosition(), power, this, null);
        remove();
    }

    /** A lit cart's blast leaves its rails and what holds them. */
    @ApiStatus.Internal
    public boolean spares(MechanicsWorld world, Point pos, Block block) {
        return primed() && (Blocks.rail(block) || Blocks.rail(world.getBlock(pos.add(0, 1, 0))));
    }

    @Override
    public boolean hurt(DamageSnapshot snap, Services services) {
        if (spent || isRemoved()) return true;
        if (snap.detail() instanceof ProjectileEntity shot && shot.isOnFire() && shot.getEntityMeta() instanceof AbstractArrowMeta) {
            explode(snap.source(), shot.getVelocity().div(TPS).lengthSquared());
            return true;
        }
        TntMinecartMeta meta = (TntMinecartMeta) getEntityMeta();
        meta.setShakingDirection(-meta.getShakingDirection());
        hurtTicks = 10;
        damage += (snap.amount() != null ? snap.amount() : 0f) * 10f;
        showDamage();
        rules().breakage().hit(this, snap, snap.source() instanceof Player p && p.getGameMode() == GameMode.CREATIVE);
        return true;
    }

    private void showDamage() {
        TntMinecartMeta meta = (TntMinecartMeta) getEntityMeta();
        meta.setShakingTicks(hurtTicks);
        meta.setShakingMultiplier(damage);
    }

    private ItemStack named(Material material) {
        Component name = getCustomName();
        return name == null ? ItemStack.of(material) : ItemStack.of(material).with(DataComponents.CUSTOM_NAME, name);
    }

    private void breakInto(ItemStack... drops) {
        MechanicsWorld world = MechanicsWorld.of(this);
        var random = ThreadLocalRandom.current();
        for (ItemStack drop : drops) {
            DroppedItemEntity.spawn(world, getPosition(), new Vec(random.nextDouble(-0.1, 0.1), 0.2, random.nextDouble(-0.1, 0.1)),
                    drop, null, 10);
        }
        remove();
    }

    private double speedSquared() { return motion.x() * motion.x() + motion.z() * motion.z(); }

    @Override
    public void setVelocity(Vec velocity) {
        motion = velocity.div(TPS);
        if (getInstance() != null) sendPacketToViewersAndSelf(getVelocityPacket());
    }

    @Override
    public Vec getVelocity() { return motion.mul(TPS); }

    @Override
    protected Vec getVelocityForPacket() { return motion; }

    @Override
    protected void movementTick() {}

    // whole vanilla ticks at the scope's rate
    @Override
    public void update(long time) {
        if (++sinceStep < TickScaler.duration(this, 1, ExplosionSystem.KEY)) return;
        sinceStep = 0;
        MechanicsWorld world = MechanicsWorld.of(this);
        if (spent || !world.isChunkLoaded(getPosition())) return;
        if (hurtTicks > 0 || damage > 0) {
            hurtTicks = Math.max(0, hurtTicks - 1);
            damage = Math.max(0, damage - 1);
            showDamage();
        }
        pushedByBodies(world);
        roll(world);
        if (spent) return;
        pushedByCarts(world);
        if (fuse > 0) fuse--;
        else if (fuse == 0) explode(null, speedSquared());
        if (hitWall && speedSquared() >= MOVING) explode(null, speedSquared());
        if (!spent && getAliveTicks() % SYNC_INTERVAL == 0) syncIfMoved();
    }

    private void roll(MechanicsWorld world) {
        Pos before = getPosition();
        boolean water = BlockContact.touching(this, 0.001, b -> b.compare(Block.WATER));
        boolean slowed = water && rules().waterSlows();
        motion = motion.sub(0, slowed ? 0.005 : 0.04, 0);
        hitWall = false;
        BlockVec cell = Track.under(world, before);
        if (cell != null) {
            Block rail = world.getBlock(cell);
            ride(world, cell, rail, slowed);
            if (rail.compare(Block.ACTIVATOR_RAIL) && powered(rail)) {
                prime(null, TntMinecartPrimeEvent.Cause.ACTIVATOR_RAIL, rules().fuseTicks());
            }
        } else {
            fly(world, slowed ? MAX_SPEED / 2 : MAX_SPEED, water);
        }
        if (spent) return;
        if (water) {
            fall = 0;
            motion = motion.add(FluidFlow.itemLegacyFlow(world, getPosition(), getBoundingBox()).mul(0.014));
        }
        turn(before);
    }

    private void ride(MechanicsWorld world, BlockVec cell, Block rail, boolean slowed) {
        fall = 0;
        Track track = Track.of(rail);
        Pos start = getPosition();
        double startHeight = track.heightAt(cell, start);
        motion = motion.add(track.downhill().mul(slowed ? 0.0078125 * 0.2 : 0.0078125));

        Vec along = track.second.sub(track.first).withY(0).normalize();
        if (motion.x() * along.x() + motion.z() * along.z() < 0) along = along.neg();
        double speed = Math.min(2.0, Math.sqrt(speedSquared()));
        motion = new Vec(along.x() * speed, motion.y(), along.z() * speed);

        boolean golden = rail.compare(Block.POWERED_RAIL);
        if (golden && !powered(rail)) motion = speed < 0.03 ? Vec.ZERO : new Vec(motion.x() * 0.5, 0, motion.z() * 0.5);

        double cap = slowed ? MAX_SPEED / 2 : MAX_SPEED;
        Pos at = start.withCoord(track.snap(cell, start)).withY(cell.y() + (track.slope() ? 1 : 0));
        at = move(world, at, new Vec(Math.clamp(motion.x(), -cap, cap), 0, Math.clamp(motion.z(), -cap, cap)));
        onGround = false;
        for (Vec exit : new Vec[]{track.first, track.second}) {
            if (exit.y() == 0 || at.blockX() - cell.blockX() != exit.x() || at.blockZ() - cell.blockZ() != exit.z()) continue;
            at = at.add(0, exit.y(), 0);
            break;
        }

        double kept = slowed ? 0.96 * 0.95 : 0.96;
        motion = new Vec(motion.x() * kept, 0, motion.z() * kept);
        BlockVec next = Track.under(world, at);
        if (next != null) {
            double height = Track.of(world.getBlock(next)).heightAt(next, at);
            double now = Math.sqrt(speedSquared());
            if (now > 0) motion = motion.mul((now + (startHeight - height) * 0.05) / now);
            at = at.withY(height);
        }
        int dx = at.blockX() - cell.blockX(), dz = at.blockZ() - cell.blockZ();
        if (dx != 0 || dz != 0) {
            double now = Math.sqrt(speedSquared());
            motion = new Vec(now * dx, motion.y(), now * dz);
        }
        if (golden && powered(rail)) boost(world, cell, track);
        refreshPosition(at, true, false);
    }

    private void boost(MechanicsWorld world, BlockVec cell, Track track) {
        double speed = Math.sqrt(speedSquared());
        if (speed > 0.01) {
            motion = motion.add(motion.x() / speed * 0.06, 0, motion.z() / speed * 0.06);
        } else if (!track.slope() && (track == Track.EAST_WEST || track == Track.NORTH_SOUTH)) {
            if (conducts(world, cell.add(track.first))) motion = track.second.mul(0.02).withY(motion.y());
            else if (conducts(world, cell.add(track.second))) motion = track.first.mul(0.02).withY(motion.y());
        }
    }

    private static boolean conducts(MechanicsWorld world, Point pos) {
        return world.getBlock(pos).registry().isRedstoneConductor();
    }

    private static boolean powered(Block rail) { return "true".equals(rail.getProperty("powered")); }

    private void fly(MechanicsWorld world, double cap, boolean water) {
        motion = new Vec(Math.clamp(motion.x(), -cap, cap), motion.y(), Math.clamp(motion.z(), -cap, cap));
        if (onGround) motion = motion.mul(0.5);
        Pos from = getPosition();
        Pos to = move(world, from, motion);
        refreshPosition(to, true, false);
        double drop = from.y() - to.y();
        if (drop > 0 && !water && (!onGround || rules().fallsLast())) fall += drop;
        if (onGround) {
            double fell = fall;
            fall = 0;
            if (fell >= EXPLODING_FALL) explode(null, fell * fell / 100);
        } else {
            motion = motion.mul(0.95f);
        }
    }

    // a stopped axis loses its motion before the wall check reads it, so only a glancing hit sets a cart off
    private Pos move(MechanicsWorld world, Pos from, Vec delta) {
        PhysicsResult result = world.simulateMovement(from, delta, getBoundingBox(), getAerodynamics(), true, true, onGround, null);
        if (!world.isChunkLoaded(result.newPosition())) return from;
        hitWall = result.collisionX() || result.collisionZ();
        onGround = result.isOnGround();
        motion = new Vec(result.collisionX() ? 0 : motion.x(), result.collisionY() ? 0 : motion.y(), result.collisionZ() ? 0 : motion.z());
        return result.newPosition();
    }

    private void turn(Pos before) {
        Pos now = getPosition();
        double dx = before.x() - now.x(), dz = before.z() - now.z();
        float yaw = before.yaw();
        if (dx * dx + dz * dz > 0.001) yaw = (float) Math.toDegrees(Math.atan2(dz, dx)) + (flipped ? 180f : 0f);
        double turned = Math.IEEEremainder(yaw - before.yaw(), 360.0);
        if (turned < -170 || turned >= 170) {
            yaw += 180f;
            flipped = !flipped;
        }
        if (yaw != now.yaw()) refreshPosition(now.withView(yaw, 0f), false, false);
    }

    private void pushedByBodies(MechanicsWorld world) {
        for (Entity body : touching(world, rules().pushReach())) {
            if (!(body instanceof LivingEntity living) || living.isDead() || body.getEntityType() == EntityType.ARMOR_STAND
                    || body instanceof Player p && p.getGameMode() == GameMode.SPECTATOR) continue;
            Vec push = pushToward(body);
            motion = motion.sub(push);
        }
    }

    private void pushedByCarts(MechanicsWorld world) {
        for (Entity body : touching(world, 0.2)) {
            if (body instanceof TntMinecart other) other.bump(this);
        }
    }

    private Iterable<Entity> touching(MechanicsWorld world, double reach) {
        BoundingBox box = getBoundingBox().expand(reach * 2, 0, reach * 2);
        return world.nearbyEntities(getPosition(), 2.5).stream()
                .filter(e -> e != this && WorldPolicy.canAffect(e, this)
                        && box.intersectBox(e.getPosition().sub(getPosition()), e.getBoundingBox()))
                .toList();
    }

    private void bump(TntMinecart other) {
        Vec push = pushToward(other);
        if (push.isZero()) return;
        double yaw = Math.toRadians(getPosition().yaw());
        double along = Math.abs(push.normalize().dot(new Vec(Math.cos(yaw), 0, Math.sin(yaw))));
        if (along < 0.8f) return;
        Vec shared = motion.add(other.motion).div(2).withY(0);
        motion = motion.mul(0.2, 1, 0.2).add(shared).sub(push);
        other.motion = other.motion.mul(0.2, 1, 0.2).add(shared).add(push);
    }

    /** {@code Entity.push}: 0.05 toward {@code other}, fading past a block. */
    private Vec pushToward(Entity other) {
        Vec gap = other.getPosition().sub(getPosition()).asVec().withY(0);
        double distance = gap.length();
        if (distance * distance < 1.0e-4) return Vec.ZERO;
        return gap.div(distance).mul(Math.min(1.0, 1.0 / distance) * 0.05);
    }

    private void syncIfMoved() {
        Pos pos = getPosition();
        if (pos.equals(syncedAt)) return;
        syncedAt = pos;
        sendPacketToViewers(new EntityPositionSyncPacket(getEntityId(), new PositionPath.Linear(pos), pos.yaw(), pos.pitch(), pos.yaw(), onGround));
        sendPacketToViewers(getVelocityPacket());
    }
}
