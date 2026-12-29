package io.github.term4.polyp.mechanics.attribute.catalog.effect;

import io.github.term4.polyp.Services;
import io.github.term4.polyp.fx.Fx;
import io.github.term4.polyp.fx.FxContext;
import io.github.term4.polyp.mechanics.attribute.source.Behavior;
import io.github.term4.polyp.mechanics.attribute.source.EntitySource;
import io.github.term4.polyp.mechanics.attribute.source.Source;
import io.github.term4.polyp.world.MechanicsWorld;
import net.kyori.adventure.key.Key;
import net.minestom.server.coordinate.BlockVec;
import net.minestom.server.entity.LivingEntity;
import net.minestom.server.instance.block.Block;
import net.minestom.server.instance.block.BlockFace;

import java.util.LinkedHashSet;
import java.util.Set;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.BiPredicate;

/** Weaving (26) - 2-3 cobwebs around the death, on replaceable cells over a sturdy top. */
public final class Weaving {

    public static final Key KEY = Key.key("minecraft:weaving");
    private static final int TRIES = 15;

    /** Every death spins; vanilla skips a mob's under {@code mobGriefing false}. */
    public static final Source MODERN = of((world, body) -> true);

    private Weaving() {}

    public static Source of(BiPredicate<MechanicsWorld, LivingEntity> spins) {
        Behavior spin = new Behavior() {
            @Override public void onDeath(Services services, LivingEntity entity, int level) {
                if (entity.getInstance() == null) return;
                MechanicsWorld world = MechanicsWorld.of(entity);
                if (spins.test(world, entity)) spin(services, world, entity);
            }
        };
        return new EntitySource(KEY) {
            @Override public Behavior behavior() { return spin; }
        };
    }

    // BlockPos.randomInCube(random, 15, pos, 1)
    private static void spin(Services services, MechanicsWorld world, LivingEntity body) {
        ThreadLocalRandom random = ThreadLocalRandom.current();
        int max = 2 + random.nextInt(2);
        var at = body.getPosition();
        Set<BlockVec> webs = new LinkedHashSet<>();
        for (int i = 0; i < TRIES && webs.size() < max; i++) {
            BlockVec cell = new BlockVec(at.blockX() + random.nextInt(-1, 2), at.blockY() + random.nextInt(-1, 2),
                    at.blockZ() + random.nextInt(-1, 2));
            if (!webs.contains(cell) && world.getBlock(cell).registry().isReplaceable()
                    && world.getBlock(cell.sub(0, 1, 0)).registry().collisionShape().isFaceFull(BlockFace.TOP)) {
                webs.add(cell);
            }
        }
        for (BlockVec cell : webs) {
            world.setBlock(cell, Block.COBWEB);
            Fx.play(services, Fx.COBWEB_SPUN, FxContext.at(world, cell));
        }
    }
}
