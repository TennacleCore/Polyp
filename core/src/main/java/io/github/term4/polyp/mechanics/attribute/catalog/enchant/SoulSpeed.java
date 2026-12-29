package io.github.term4.polyp.mechanics.attribute.catalog.enchant;

import io.github.term4.polyp.Services;
import io.github.term4.polyp.fx.Fx;
import io.github.term4.polyp.fx.FxContext;
import io.github.term4.polyp.mechanics.attribute.source.ArmorSource;
import io.github.term4.polyp.mechanics.attribute.source.Behavior;
import io.github.term4.polyp.mechanics.attribute.source.Source;
import io.github.term4.polyp.mechanics.durability.DurabilitySystem;
import io.github.term4.polyp.tracking.motion.MotionTracker;
import io.github.term4.polyp.world.MechanicsWorld;
import net.kyori.adventure.key.Key;
import net.minestom.server.coordinate.Point;
import net.minestom.server.coordinate.Vec;
import net.minestom.server.entity.Entity;
import net.minestom.server.entity.EquipmentSlot;
import net.minestom.server.entity.LivingEntity;
import net.minestom.server.entity.Player;
import net.minestom.server.entity.attribute.Attribute;
import net.minestom.server.entity.attribute.AttributeInstance;
import net.minestom.server.entity.attribute.AttributeModifier;
import net.minestom.server.entity.attribute.AttributeOperation;
import net.minestom.server.instance.block.Block;
import net.minestom.server.tag.Tag;

import java.util.List;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.IntToDoubleFunction;
import java.util.function.Predicate;

/**
 * Soul Speed (26 only), re-judged on each block change as 26's {@code location_changed}: a jump off the soul block
 * keeps the boost until the next landing elsewhere.
 */
public final class SoulSpeed {

    public static final Key KEY = Key.key("minecraft:soul_speed");
    private static final Key MODIFIER = Key.key("minecraft:enchantment.soul_speed");
    private static final Tag<Point> LAST_BLOCK = Tag.Transient("polyp:soul_speed.block");

    public static final Predicate<Block> SOUL_BLOCKS = b -> b.compare(Block.SOUL_SAND) || b.compare(Block.SOUL_SOIL);
    public static final Source INSTANCE = of(level -> 0.0405 + 0.0105 * (level - 1), 1.0, 0.04, SOUL_BLOCKS);

    private SoulSpeed() {}

    /** {@code efficiency} feeds 26's {@code movement_efficiency}, which lerps the block's speed factor toward 1. */
    public static Source of(IntToDoubleFunction speed, double efficiency, double wearChance, Predicate<Block> blocks) {
        return new SoulSpeedSource(speed, efficiency, wearChance, blocks);
    }

    private static final class SoulSpeedSource extends ArmorSource implements Behavior {
        private final IntToDoubleFunction speed;
        private final double efficiency;
        private final double wearChance;
        private final Predicate<Block> blocks;

        private SoulSpeedSource(IntToDoubleFunction speed, double efficiency, double wearChance, Predicate<Block> blocks) {
            super(KEY);
            this.speed = speed;
            this.efficiency = efficiency;
            this.wearChance = wearChance;
            this.blocks = blocks;
        }

        @Override public List<Mod> modifiers(int level) { return List.of(); }
        @Override public Behavior behavior() { return this; }
        @Override public int tickInterval(int level) { return 1; }

        @Override public void onRemove(Entity entity, int level) {
            entity.removeTag(LAST_BLOCK);
            if (entity instanceof LivingEntity living) boost(living, 0);
        }

        @Override public void onTick(Services services, Entity entity, int level) {
            if (!(entity instanceof LivingEntity living) || entity.getInstance() == null) return;
            boolean flying = entity instanceof Player p && p.isFlying();
            boolean grounded = MotionTracker.onGround(entity, 0);
            boolean onSoul = blocks.test(MechanicsWorld.viewed(entity).getBlock(entity.getPosition().sub(0, 0.5000001, 0)));
            Point pos = entity.getPosition();
            Point block = new Vec(pos.blockX(), pos.blockY(), pos.blockZ());
            Point last = entity.getTag(LAST_BLOCK);
            if (last == null || !last.samePoint(block)) {
                entity.setTag(LAST_BLOCK, block);
                boolean active = boosted(living);
                boolean keep = entity.getVehicle() == null && !flying && (active ? onSoul || !grounded : onSoul);
                boost(living, keep ? level : 0);
                DurabilitySystem durability = services.durability();
                if (grounded && onSoul && durability != null && ThreadLocalRandom.current().nextDouble() < wearChance) {
                    durability.damage(living, EquipmentSlot.BOOTS, 1);
                }
            }
            Vec moved = MotionTracker.positionDelta(entity);
            if (entity.getAliveTicks() % 5 == 0 && !flying && grounded && onSoul
                    && moved.x() * moved.x() + moved.z() * moved.z() > 1e-10) {
                Fx.play(services, Fx.SOUL_SPEED, FxContext.of(entity).withDetail(moved));
            }
        }

        private void boost(LivingEntity living, int level) {
            AttributeInstance move = living.getAttribute(Attribute.MOVEMENT_SPEED);
            AttributeInstance eff = living.getAttribute(Attribute.MOVEMENT_EFFICIENCY);
            if (level <= 0) {
                move.removeModifier(MODIFIER);
                eff.removeModifier(MODIFIER);
                return;
            }
            move.addModifier(new AttributeModifier(MODIFIER, speed.applyAsDouble(level), AttributeOperation.ADD_VALUE));
            eff.addModifier(new AttributeModifier(MODIFIER, efficiency, AttributeOperation.ADD_VALUE));
        }

        private static boolean boosted(LivingEntity living) {
            return living.getAttribute(Attribute.MOVEMENT_SPEED).modifiers().stream().anyMatch(m -> m.id().equals(MODIFIER));
        }
    }
}
