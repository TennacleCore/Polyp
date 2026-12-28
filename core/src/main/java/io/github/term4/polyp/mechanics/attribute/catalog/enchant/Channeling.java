package io.github.term4.polyp.mechanics.attribute.catalog.enchant;

import io.github.term4.polyp.Polyp;
import io.github.term4.polyp.fx.Fx;
import io.github.term4.polyp.fx.FxContext;
import io.github.term4.polyp.mechanics.lightning.LightningBolt;
import io.github.term4.polyp.mechanics.lightning.LightningConfig;
import io.github.term4.polyp.mechanics.projectile.ProjectileBehavior;
import io.github.term4.polyp.mechanics.projectile.entities.ManagedProjectile;
import io.github.term4.polyp.util.weather.Rain;
import io.github.term4.polyp.world.MechanicsWorld;
import net.kyori.adventure.key.Key;
import net.minestom.server.coordinate.Point;
import net.minestom.server.coordinate.Pos;
import net.minestom.server.entity.Entity;
import net.minestom.server.instance.Instance;
import net.minestom.server.instance.Weather;
import net.minestom.server.instance.block.Block;
import net.minestom.server.registry.RegistryTag;
import org.jetbrains.annotations.Nullable;

import java.util.function.Predicate;

/** A thrown projectile that calls a bolt down on what it hits under an open sky, or on a lightning rod. */
public record Channeling(Predicate<Instance> weather, Rain.Sky sky, Predicate<Block> rods, LightningConfig bolt)
        implements ProjectileBehavior {

    public static final Key KEY = Key.key("minecraft:channeling");

    public static final Predicate<Instance> THUNDERING = instance -> {
        Weather w = instance.getWeather();
        return w.thunderLevel() * w.rainLevel() > 0.9f;
    };

    private static final RegistryTag<Block> RODS = Block.staticRegistry().getTag(Key.key("minecraft:lightning_rods"));
    public static final Predicate<Block> LIGHTNING_RODS = b -> RODS != null && RODS.contains(b);

    public static final Channeling VANILLA = new Channeling(THUNDERING, Rain.Sky.MOTION_BLOCKING, LIGHTNING_RODS,
            LightningConfig.builder().build());

    @Override
    public void onImpact(ManagedProjectile projectile, @Nullable Entity hit) {
        MechanicsWorld world = MechanicsWorld.of(projectile);
        if (!weather.test(world.instance())) return;
        if (hit != null) {
            Pos at = hit.getPosition();
            if (sky.open(world, at.blockX(), at.blockY(), at.blockZ())) summon(projectile, world, at, hit);
            return;
        }
        Point cell = projectile.impactCell();
        if (cell == null || !rods.test(world.getBlock(cell))) return;
        // the rod blocks motion, not sky light
        if (!sky.open(world, cell.blockX(), cell.blockY() + 1, cell.blockZ())) return;
        Point contact = projectile.impactPosition() != null ? projectile.impactPosition() : cell.add(0.5, 0.5, 0.5);
        summon(projectile, world, clampInto(contact, cell), projectile);
    }

    private void summon(ManagedProjectile projectile, MechanicsWorld world, Point at, Entity heard) {
        world.spawn(new LightningBolt(bolt, projectile.getShooter()), Pos.fromPoint(at));
        if (Polyp.getInstance().isInitialized()) {
            Fx.play(Polyp.getInstance().services(), Fx.TRIDENT_THUNDER, FxContext.at(world, at, heard));
        }
    }

    // BlockPos.clampLocationWithin
    private static Pos clampInto(Point p, Point cell) {
        return new Pos(clamp(p.x(), cell.blockX()), clamp(p.y(), cell.blockY()), clamp(p.z(), cell.blockZ()));
    }

    private static double clamp(double v, int lo) {
        return Math.clamp(v, lo + 1.0E-7, lo + 1 - 1.0E-7);
    }
}
