package io.github.term4.polyp.mechanics.attribute.catalog.enchant;

import io.github.term4.polyp.mechanics.attribute.combat.DamageImmunity;
import io.github.term4.polyp.mechanics.damage.types.burning.CampfireDamage;
import io.github.term4.polyp.mechanics.damage.types.floor.HotFloorDamage;
import java.util.Set;
import io.github.term4.polyp.Services;
import io.github.term4.polyp.mechanics.attribute.source.ArmorSource;
import io.github.term4.polyp.mechanics.attribute.source.Behavior;
import io.github.term4.polyp.mechanics.attribute.source.Source;
import io.github.term4.polyp.tracking.motion.MotionTracker;
import io.github.term4.polyp.world.MechanicsWorld;
import net.kyori.adventure.key.Key;
import net.minestom.server.collision.BoundingBox;
import net.minestom.server.coordinate.BlockVec;
import net.minestom.server.coordinate.Point;
import net.minestom.server.entity.Entity;
import net.minestom.server.entity.GameMode;
import net.minestom.server.entity.LivingEntity;
import net.minestom.server.entity.Player;
import net.minestom.server.instance.block.Block;
import net.minestom.server.tag.Tag;

import java.util.List;
import java.util.function.BiConsumer;
import java.util.function.IntToDoubleFunction;

/** Frost Walker (26 only): freezes still water in a disk under the wearer on each grounded block change. */
public final class FrostWalker {

    public static final Key KEY = Key.key("minecraft:frost_walker");
    private static final Tag<BlockVec> LAST_BLOCK = Tag.Transient("polyp:frost_walker.block");

    /** Places the ice and nothing more: aging and melting are the world's block behavior. */
    public static final BiConsumer<MechanicsWorld, BlockVec> FROSTED_ICE = (world, cell) -> world.setBlock(cell, Block.FROSTED_ICE);

    public static final Source INSTANCE = of(level -> Math.min(16, 3 + (level - 1)), FROSTED_ICE, Set.of(HotFloorDamage.KEY, CampfireDamage.KEY));

    private FrostWalker() {}

    /** {@code freeze} turns each still water cell; {@code immuneTo}: damage type keys the wearer takes none of. */
    public static Source of(IntToDoubleFunction radius, BiConsumer<MechanicsWorld, BlockVec> freeze, Set<Key> immuneTo) {
        return new FrostWalkerSource(radius, freeze, Set.copyOf(immuneTo));
    }

    private static final class FrostWalkerSource extends ArmorSource implements Behavior, DamageImmunity {
        private final IntToDoubleFunction radius;
        private final BiConsumer<MechanicsWorld, BlockVec> ice;
        private final Set<Key> immuneTo;

        private FrostWalkerSource(IntToDoubleFunction radius, BiConsumer<MechanicsWorld, BlockVec> ice, Set<Key> immuneTo) {
            super(KEY);
            this.radius = radius;
            this.ice = ice;
            this.immuneTo = immuneTo;
        }

        @Override public boolean immuneTo(Key damageType) { return immuneTo.contains(damageType); }

        @Override public List<Mod> modifiers(int level) { return List.of(); }
        @Override public Behavior behavior() { return this; }
        @Override public int tickInterval(int level) { return 1; }
        @Override public void onRemove(Entity entity, int level) { entity.removeTag(LAST_BLOCK); }

        @Override public void onTick(Services services, Entity entity, int level) {
            if (entity.getInstance() == null) return;
            Point pos = entity.getPosition();
            BlockVec block = new BlockVec(pos.blockX(), pos.blockY(), pos.blockZ());
            if (block.equals(entity.getTag(LAST_BLOCK))) return;
            entity.setTag(LAST_BLOCK, block);
            if (entity.getVehicle() != null || !MotionTracker.onGround(entity, 0)) return;
            freeze(MechanicsWorld.of(entity), pos, (int) radius.applyAsDouble(level));
        }

        // ReplaceDisk at offset -1, height 1
        private void freeze(MechanicsWorld world, Point at, int dist) {
            int cy = at.blockY() - 1;
            for (int x = at.blockX() - dist; x <= at.blockX() + dist; x++) {
                for (int z = at.blockZ() - dist; z <= at.blockZ() + dist; z++) {
                    double dx = x + 0.5 - at.x(), dz = z + 0.5 - at.z();
                    if (dx * dx + dz * dz >= dist * dist) continue;
                    BlockVec cell = new BlockVec(x, cy, z);
                    if (freezes(world, cell)) ice.accept(world, cell);
                }
            }
        }

        private static boolean freezes(MechanicsWorld world, BlockVec cell) {
            Block block = world.getBlock(cell);
            if (!block.compare(Block.WATER) || !"0".equals(block.getProperty("level"))) return false;
            Block above = world.getBlock(cell.add(0, 1, 0));
            if (!above.compare(Block.AIR) && !above.compare(Block.CAVE_AIR) && !above.compare(Block.VOID_AIR)) return false;
            for (Entity e : world.nearbyEntities(cell.add(0.5, 0.5, 0.5), 3)) {
                if (blocksBuilding(e) && overlaps(cell, e)) return false;
            }
            return true;
        }

        // strict, as vanilla's AABB test: feet resting on the cell's top don't count
        private static boolean overlaps(BlockVec cell, Entity e) {
            BoundingBox box = e.getBoundingBox();
            Point p = e.getPosition();
            return p.x() + box.minX() < cell.x() + 1 && p.x() + box.maxX() > cell.x()
                    && p.y() + box.minY() < cell.y() + 1 && p.y() + box.maxY() > cell.y()
                    && p.z() + box.minZ() < cell.z() + 1 && p.z() + box.maxZ() > cell.z();
        }

        private static boolean blocksBuilding(Entity e) {
            if (!(e instanceof LivingEntity living) || living.isDead()) return false;
            return !(e instanceof Player p && p.getGameMode() == GameMode.SPECTATOR);
        }
    }
}
