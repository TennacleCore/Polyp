package io.github.term4.polyp.util.weather;

import io.github.term4.polyp.world.MechanicsWorld;
import net.minestom.server.MinecraftServer;
import net.minestom.server.entity.Entity;
import net.minestom.server.instance.Instance;
import net.minestom.server.instance.block.Block;
import net.minestom.server.registry.RegistryKey;
import net.minestom.server.world.biome.Biome;

/**
 * Where rain falls ({@code Level.precipitationAt}): the world's rain level, an open sky above, and a climate that
 * rains rather than snows. Each part is swappable.
 */
public record Rain(float minLevel, Sky sky, Climate climate) {

    /** Whether rain reaches {@code (x, y, z)}. */
    @FunctionalInterface
    public interface Sky {
        boolean open(MechanicsWorld world, int x, int y, int z);

        /** The MOTION_BLOCKING heightmap: nothing solid or fluid at or above the block. Sky light is not read. */
        Sky MOTION_BLOCKING = (world, x, y, z) -> {
            var dimension = world.instance().getCachedDimensionType();
            int top = dimension.minY() + dimension.height();
            for (int by = y; by < top; by++) {
                if (blocksMotionOrHoldsFluid(world.getBlock(x, by, z))) return false;
            }
            return true;
        };
    }

    /** Whether the climate at {@code (x, y, z)} gives rain. */
    @FunctionalInterface
    public interface Climate {
        boolean rains(Instance instance, int x, int y, int z);

        /** {@code Biome.getPrecipitationAt}: a precipitating biome at 0.15 or warmer after height and frozen-ocean adjustment. */
        static Climate biome(int seaLevel) {
            return (instance, x, y, z) -> {
                Biome biome = biomeAt(instance, x, y, z);
                return biome != null && biome.hasPrecipitation() && temperature(biome, x, y, z, seaLevel) >= 0.15F;
            };
        }
    }

    public boolean at(MechanicsWorld world, int x, int y, int z) {
        Instance instance = world.instance();
        return instance.getWeather().rainLevel() > minLevel && sky.open(world, x, y, z) && climate.rains(instance, x, y, z);
    }

    /** {@code Entity.isInRain}: the feet block or the block at the top of the box. */
    public boolean reaches(Entity entity) {
        if (entity.getInstance() == null) return false;
        MechanicsWorld world = MechanicsWorld.of(entity);
        var pos = entity.getPosition();
        int top = (int) Math.floor(pos.y() + entity.getBoundingBox().maxY());
        return at(world, pos.blockX(), pos.blockY(), pos.blockZ())
                || at(world, pos.blockX(), top, pos.blockZ());
    }

    // cobweb and bamboo sapling are solid but don't block motion
    private static boolean blocksMotionOrHoldsFluid(Block block) {
        if (block.registry().isLiquid() || "true".equals(block.getProperty("waterlogged"))) return true;
        return block.registry().isSolid() && !block.compare(Block.COBWEB) && !block.compare(Block.BAMBOO_SAPLING);
    }

    private static Biome biomeAt(Instance instance, int x, int y, int z) {
        RegistryKey<Biome> key = instance.getBiome(x, y, z);
        return key != null ? MinecraftServer.getBiomeRegistry().get(key) : null;
    }

    static float temperature(Biome biome, int x, int y, int z, int seaLevel) {
        float adjusted = biome.temperatureModifier() == Biome.TemperatureModifier.FROZEN
                ? frozen(x, z, biome.temperature()) : biome.temperature();
        int snowLevel = seaLevel + 17;
        if (y <= snowLevel) return adjusted;
        float v = ClimateNoise.TEMPERATURE.get(x / 8.0F, z / 8.0F) * 8.0F;
        return adjusted - (v + y - snowLevel) * 0.05F / 40.0F;
    }

    private static float frozen(int x, int z, float base) {
        double large = ClimateNoise.frozen(x * 0.05, z * 0.05) * 7.0F;
        double edge = ClimateNoise.BIOME_INFO.get(x * 0.2, z * 0.2);
        if (large + edge < 0.3 && ClimateNoise.BIOME_INFO.get(x * 0.09, z * 0.09) < 0.8) return 0.2F;
        return base;
    }
}
