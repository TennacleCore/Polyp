package io.github.term4.polyp.mechanics.frost;

import io.github.term4.polyp.Polyp;
import io.github.term4.polyp.mechanics.fluids.FluidSystem;
import io.github.term4.polyp.world.BlockTicks;
import io.github.term4.polyp.world.MechanicsWorld;
import net.minestom.server.coordinate.BlockVec;
import net.minestom.server.coordinate.Point;
import net.minestom.server.instance.block.Block;
import net.minestom.server.tag.Tag;
import net.minestom.server.utils.Direction;
import org.jetbrains.annotations.NotNull;

import java.util.concurrent.ThreadLocalRandom;
import java.util.function.ToIntBiFunction;

/** 26 {@code FrostedIceBlock}: ages on scheduled ticks once the light is high enough, and melts back to water at 3. */
public final class FrostedIce {

    private static final Tag<Rules> RULES = Tag.Transient("polyp:frosted_ice.rules");

    /** Max of block and sky light; vanilla also takes the night's sky darkening off the sky light. */
    public static final ToIntBiFunction<MechanicsWorld, BlockVec> DAYLIGHT = (world, pos) ->
            Math.max(world.instance().getBlockLight(pos.blockX(), pos.blockY(), pos.blockZ()),
                    world.instance().getSkyLight(pos.blockX(), pos.blockY(), pos.blockZ()));

    /**
     * {@code ageChance}: the odds a tick may age a block with 4+ frosted neighbors; one with fewer always may.
     * It ages when {@code light} exceeds {@code meltLight - age}.
     */
    public record Rules(int placeMin, int placeMax, int retryMin, int retryMax, double ageChance, int meltLight,
                        ToIntBiFunction<MechanicsWorld, BlockVec> light, Block meltsInto) {
        // 11 less the ice's light dampening of 1
        public static final Rules VANILLA = new Rules(60, 120, 20, 40, 1.0 / 3, 10, DAYLIGHT, Block.WATER);
    }

    private FrostedIce() {}

    private static final class Ticks {
        static final BlockTicks INSTANCE = new BlockTicks(FrostedIce::tick);
    }

    /** Sets fresh frosted ice at {@code pos} and starts its melt clock under {@code rules}. */
    public static void place(@NotNull MechanicsWorld world, @NotNull Point pos, @NotNull Rules rules) {
        world.setTag(RULES, rules);
        world.setBlock(pos, Block.FROSTED_ICE);
        schedule(world, pos, rules.placeMin(), rules.placeMax());
    }

    private static void schedule(MechanicsWorld world, Point pos, int min, int max) {
        Ticks.INSTANCE.schedule(world, pos, ThreadLocalRandom.current().nextInt(min, max + 1));
    }

    private static void tick(MechanicsWorld world, BlockVec pos) {
        Rules rules = world.getTag(RULES);
        Block block = world.getBlock(pos);
        if (rules == null || !block.compare(Block.FROSTED_ICE)) return;
        if (ThreadLocalRandom.current().nextDouble() < rules.ageChance() || fewerNeighbors(world, pos, 4)) {
            if (rules.light().applyAsInt(world, pos) > rules.meltLight() - age(block) && age(world, pos, block, rules)) {
                for (Direction d : Direction.values()) {
                    BlockVec next = pos.add(d.normalX(), d.normalY(), d.normalZ());
                    Block neighbor = world.getBlock(next);
                    if (neighbor.compare(Block.FROSTED_ICE) && !age(world, next, neighbor, rules)) {
                        schedule(world, next, rules.retryMin(), rules.retryMax());
                    }
                }
                return;
            }
        }
        schedule(world, pos, rules.retryMin(), rules.retryMax());
    }

    // true once it melted
    private static boolean age(MechanicsWorld world, BlockVec pos, Block block, Rules rules) {
        int age = age(block);
        if (age < 3) {
            world.setBlock(pos, block.withProperty("age", String.valueOf(age + 1)));
            return false;
        }
        world.setBlock(pos, rules.meltsInto());
        FluidSystem fluids = Polyp.getInstance().module(FluidSystem.class);
        if (fluids != null) fluids.placed(world, pos);
        return true;
    }

    private static int age(Block block) {
        String age = block.getProperty("age");
        return age != null ? Integer.parseInt(age) : 0;
    }

    private static boolean fewerNeighbors(MechanicsWorld world, BlockVec pos, int limit) {
        int count = 0;
        for (Direction d : Direction.values()) {
            if (world.getBlock(pos.add(d.normalX(), d.normalY(), d.normalZ())).compare(Block.FROSTED_ICE) && ++count >= limit) {
                return false;
            }
        }
        return true;
    }
}
