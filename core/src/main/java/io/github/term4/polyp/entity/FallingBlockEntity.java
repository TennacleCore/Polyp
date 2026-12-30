package io.github.term4.polyp.entity;

import io.github.term4.polyp.Polyp;
import io.github.term4.polyp.fx.Fx;
import io.github.term4.polyp.fx.FxContext;
import io.github.term4.polyp.mechanics.damage.DamageConfigResolver.DamageContext;
import io.github.term4.polyp.mechanics.damage.DamageProducers;
import io.github.term4.polyp.mechanics.damage.DamageSnapshot;
import io.github.term4.polyp.mechanics.damage.DamageSystem;
import io.github.term4.polyp.mechanics.damage.types.DamageType;
import io.github.term4.polyp.mechanics.damage.types.falling.FallingAnvilDamage;
import io.github.term4.polyp.mechanics.damage.types.falling.FallingBlockConfig;
import io.github.term4.polyp.mechanics.damage.types.falling.FallingHit;
import io.github.term4.polyp.mechanics.damage.types.falling.FallingStalactiteDamage;
import io.github.term4.polyp.util.tick.TickScaler;
import io.github.term4.polyp.tracking.motion.VelocityRule;
import io.github.term4.polyp.world.MechanicsWorld;
import net.kyori.adventure.nbt.BinaryTagTypes;
import net.kyori.adventure.nbt.CompoundBinaryTag;
import net.kyori.adventure.nbt.DoubleBinaryTag;
import net.kyori.adventure.nbt.ListBinaryTag;
import net.minestom.server.collision.Aerodynamics;
import net.minestom.server.coordinate.Point;
import net.minestom.server.coordinate.Pos;
import net.minestom.server.coordinate.Vec;
import net.minestom.server.entity.Entity;
import net.minestom.server.entity.EntityType;
import net.minestom.server.entity.LivingEntity;
import net.minestom.server.entity.metadata.other.FallingBlockMeta;
import net.minestom.server.instance.block.Block;
import net.minestom.server.item.ItemStack;
import net.minestom.server.item.Material;
import org.jetbrains.annotations.NotNull;

import java.util.List;
import java.util.concurrent.ThreadLocalRandom;

/**
 * 1.8 {@code EntityFallingBlock}: gravity before the move, ×0.98 drag after; the first tick clears the origin
 * block. Landing places into a fallable-into cell (air/fire/liquid) unless the cell below is one too, else
 * drops the item (sand landing on a torch). Steps against ITS world's blocks, so shard towers carry it.
 */
public final class FallingBlockEntity extends PolypEntity.Base {

    private static final int MAX_FALL_TICKS = 600;

    private static final String[] ANVIL_STAGES = {"anvil", "chipped_anvil", "damaged_anvil"};

    private Block block;
    private final Point origin;
    private Vec motion = Vec.ZERO;
    private int fallTime;
    private float fallDistance;
    private int length; // a stalactite's, on its tip alone

    private FallingBlockEntity(Block block, Point origin) {
        super(EntityType.FALLING_BLOCK);
        this.block = block;
        this.origin = origin;
        setBoundingBox(0.98, 0.98, 0.98);
        ((FallingBlockMeta) getEntityMeta()).setBlock(block);
        // fallTime rides both stamps: a twin past tick 0 must not re-clear (or re-check) the origin
        setTag(MechanicsWorld.ENTITY_COPY, () -> {
            FallingBlockEntity copy = new FallingBlockEntity(block, origin);
            copy.motion = motion;
            copy.fallTime = fallTime;
            copy.fallDistance = fallDistance;
            copy.length = length;
            return copy;
        });
        setTag(MechanicsWorld.ENTITY_SAVE, () -> CompoundBinaryTag.builder().putString("id", "polyp:falling_block")
                .putInt("state", block.stateId())
                .putInt("originX", origin.blockX()).putInt("originY", origin.blockY()).putInt("originZ", origin.blockZ())
                .putInt("fallTime", fallTime)
                .putFloat("fallDistance", fallDistance)
                .putInt("length", length)
                .put("vel", ListBinaryTag.builder(BinaryTagTypes.DOUBLE)
                        .add(DoubleBinaryTag.doubleBinaryTag(motion.x()))
                        .add(DoubleBinaryTag.doubleBinaryTag(motion.y()))
                        .add(DoubleBinaryTag.doubleBinaryTag(motion.z())).build())
                .build());
    }

    /** The load-side reviver for {@code "polyp:falling_block"} descriptors. */
    public static @NotNull FallingBlockEntity fromSave(@NotNull CompoundBinaryTag data) {
        Block block = Block.fromStateId(data.getInt("state"));
        FallingBlockEntity e = new FallingBlockEntity(block != null ? block : Block.SAND,
                new Vec(data.getInt("originX"), data.getInt("originY"), data.getInt("originZ")));
        e.fallTime = data.getInt("fallTime");
        e.fallDistance = data.getFloat("fallDistance");
        e.length = data.getInt("length");
        ListBinaryTag vel = data.getList("vel", BinaryTagTypes.DOUBLE);
        if (vel.size() == 3) e.motion = new Vec(vel.getDouble(0), vel.getDouble(1), vel.getDouble(2));
        return e;
    }

    /** Spawns at the 1.8 anchor (block center x/z, block-bottom y); the first tick clears {@code origin}. */
    public static FallingBlockEntity spawn(@NotNull MechanicsWorld world, @NotNull Point origin, @NotNull Block block) {
        FallingBlockEntity e = new FallingBlockEntity(block, origin);
        world.spawn(e, new Pos(origin.blockX() + 0.5, origin.blockY(), origin.blockZ() + 0.5));
        return e;
    }

    /** 26's {@code spawnFallingStalactite}: every hanging dripstone block from {@code top} down falls; the tip is what hurts. */
    public static void dropStalactite(@NotNull MechanicsWorld world, @NotNull Point top) {
        Point at = top;
        for (Block block = world.getBlock(at); hanging(block); block = world.getBlock(at)) {
            FallingBlockEntity e = spawn(world, at, block);
            String thickness = block.getProperty("thickness");
            if ("tip".equals(thickness) || "tip_merge".equals(thickness)) {
                e.length = 1 + top.blockY() - at.blockY();
                return;
            }
            at = at.add(0, -1, 0);
        }
    }

    private static boolean hanging(Block block) {
        return block.compare(Block.POINTED_DRIPSTONE) && "down".equals(block.getProperty("vertical_direction"));
    }

    /** 1.8 {@code BlockFalling.canFallInto}: air, fire, or a liquid. */
    public static boolean canFallInto(@NotNull Block b) {
        return b.air() || b.compare(Block.FIRE) || b.liquid();
    }

    @Override
    protected void movementTick() {
        this.gravityTickCount = onGround ? 0 : gravityTickCount + 1;
        if (vehicle != null || getInstance() == null) return;
        double from = getPosition().y();
        stepAgainstWorld();
        fallDistance += (float) Math.max(0, from - getPosition().y());
    }

    @Override
    public void update(long time) {
        if (isRemoved()) return;
        MechanicsWorld world = MechanicsWorld.of(this);
        if (fallTime++ == 0) {
            if (world.getBlock(origin).compare(block)) {
                world.setBlock(origin, Block.AIR);
                world.applyPhysics(origin);
            } else {
                remove();
                return;
            }
        }
        Aerodynamics aero = TickScaler.aerodynamics(this, VelocityRule.aerodynamicsOf(this));
        double drag = aero.verticalAirResistance();
        motion = new Vec(motion.x() * aero.horizontalAirResistance(),
                (motion.y() - aero.gravity()) * drag,
                motion.z() * aero.horizontalAirResistance());
        this.velocity = gravityLeadVector(motion);

        if (onGround) {
            land(world);
        } else if (getPosition().y() < world.dimension().minY() - 32 || fallTime > MAX_FALL_TICKS) {
            remove();
        }
    }

    private void land(MechanicsWorld world) {
        boolean broke = !hurtBelow(world);
        remove();
        Point cell = getPosition().asVec().apply(Vec.Operator.FLOOR);
        Block at = world.getBlock(cell);
        Block below = world.getBlock(cell.add(0, -1, 0));
        if (broke) {
            Fx.play(Polyp.getInstance().services(), Fx.ANVIL_BREAK, FxContext.at(world, cell));
        } else if (canFallInto(at) && !canFallInto(below) && !hanging(block)) {
            world.setBlock(cell, block);
            world.applyPhysics(cell);
            if (anvilStage() >= 0) Fx.play(Polyp.getInstance().services(), Fx.ANVIL_LAND, FxContext.at(world, cell));
        } else {
            if (hanging(block)) Fx.play(Polyp.getInstance().services(), Fx.STALACTITE_LAND, FxContext.at(world, cell));
            Material material = block.material();
            if (material != null) {
                DroppedItemEntity.spawn(world, new Pos(cell.blockX() + 0.5, cell.blockY() + 0.5, cell.blockZ() + 0.5),
                        Vec.ZERO, ItemStack.of(material), null, 10);
            }
        }
    }

    /** False once the landing broke the block. */
    private boolean hurtBelow(MechanicsWorld world) {
        int stage = anvilStage();
        DamageType type = stage >= 0 ? FallingAnvilDamage.INSTANCE : length > 0 ? FallingStalactiteDamage.INSTANCE : null;
        DamageSystem damage = Polyp.getInstance().services().damage();
        if (type == null || damage == null) return true;
        DamageSnapshot hit = DamageSnapshot.of(this, type).withSource(this).withDetail(new FallingHit(block, fallDistance, length));
        for (Entity e : world.nearbyEntities(getPosition(), 4)) {
            if (e instanceof LivingEntity living && !living.isDead() && getBoundingBox().intersectEntity(getPosition(), e)) {
                DamageProducers.emit(damage, hit.withTarget(e));
            }
        }
        DamageContext ctx = damage.contextFor(hit);
        if (stage < 0 || !DamageSystem.typeEnabled(ctx) || ctx.baseAmount() <= 0 || !(ctx.typeConfig() instanceof FallingBlockConfig cfg)
                || ThreadLocalRandom.current().nextDouble() >= cfg.chipChance(ctx)) return true;
        if (stage == ANVIL_STAGES.length - 1) return false;
        block = Block.fromKey(ANVIL_STAGES[stage + 1]).withProperties(block.properties());
        return true;
    }

    private int anvilStage() {
        return List.of(ANVIL_STAGES).indexOf(block.key().value());
    }
}
