package io.github.term4.polyp.mechanics.damage.types.freezing;

import io.github.term4.polyp.Polyp;
import io.github.term4.polyp.fx.Fx;
import io.github.term4.polyp.fx.FxContext;
import io.github.term4.polyp.mechanics.damage.DamageConfigResolver.DamageContext;
import io.github.term4.polyp.mechanics.damage.DamageSnapshot;
import io.github.term4.polyp.mechanics.damage.DamageSystem;
import io.github.term4.polyp.mechanics.damage.types.DamageType;
import io.github.term4.polyp.mechanics.damage.types.VanillaTypes;
import io.github.term4.polyp.util.tick.TickContext;
import io.github.term4.polyp.util.tick.TickPhase;
import io.github.term4.polyp.util.tick.TickSystem;
import io.github.term4.polyp.util.BlockContact;
import io.github.term4.polyp.world.MechanicsWorld;
import net.kyori.adventure.key.Key;
import net.minestom.server.coordinate.Vec;
import net.minestom.server.entity.Entity;
import net.minestom.server.entity.EntityType;
import net.minestom.server.entity.EquipmentSlot;
import net.minestom.server.entity.GameMode;
import net.minestom.server.entity.LivingEntity;
import net.minestom.server.entity.Player;
import net.minestom.server.entity.attribute.Attribute;
import net.minestom.server.entity.attribute.AttributeInstance;
import net.minestom.server.entity.attribute.AttributeModifier;
import net.minestom.server.entity.attribute.AttributeOperation;
import net.minestom.server.instance.block.Block;
import net.minestom.server.item.Material;
import net.minestom.server.potion.PotionEffect;
import net.minestom.server.registry.RegistryTag;
import net.minestom.server.registry.TagKey;
import net.minestom.server.tag.Tag;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * Freezing ({@code minecraft:freeze}): powder snow and the Freezing effect fill {@code TICKS_FROZEN}, which thaws
 * otherwise. A frozen body is slowed, and hurt while full. The count rides entity metadata: the client draws the frost.
 */
public final class FreezeDamage extends DamageType {

    public static final Key KEY = Key.key("minecraft:freeze");
    public static final FreezeDamage INSTANCE = new FreezeDamage();

    private static final Key SLOW = Key.key("minecraft:powder_snow");
    private static final Tag<Double> SLOWED = Tag.Transient("polyp:freeze-slow");
    private static final EquipmentSlot[] ARMOR = {
            EquipmentSlot.HELMET, EquipmentSlot.CHESTPLATE, EquipmentSlot.LEGGINGS, EquipmentSlot.BOOTS};
    private static final RegistryTag<Material> IMMUNE_WEARABLES =
            Material.staticRegistry().getTag(TagKey.ofHash("#minecraft:freeze_immune_wearables"));
    private static final RegistryTag<EntityType> IMMUNE_TYPES =
            EntityType.staticRegistry().getTag(TagKey.ofHash("#minecraft:immune_to_freezing"));
    private static final RegistryTag<EntityType> EXTRA_TYPES =
            EntityType.staticRegistry().getTag(TagKey.ofHash("#minecraft:freeze_hurts_extra_types"));

    private volatile @Nullable DamageSystem system;
    private TickSystem.@Nullable Registration hook;

    private FreezeDamage() {
        super(KEY, "Freezing", VanillaTypes.FREEZE, FreezeConfig.builder().key(KEY).baseAmount(1.0).build());
    }

    @Override
    public synchronized void enable(DamageSystem system, Polyp polyp) {
        this.system = system;
        if (hook == null) hook = TickSystem.register(TickPhase.DEFAULT, this::tick);
    }

    @Override
    public synchronized void disable() {
        if (hook != null) { hook.cancel(); hook = null; }
        system = null;
    }

    public static int frozen(Entity entity) { return entity.getEntityMeta().getTickFrozen(); }

    private void tick(TickContext ctx) {
        DamageSystem sys = system;
        if (sys == null) return;
        for (Entity entity : ctx.world().entities()) {
            if (entity instanceof LivingEntity living && ctx.owns(living) && !living.isDead()) step(living, sys);
        }
    }

    // LivingEntity.aiStep's freezing pass, with powder snow's entityInside (FREEZE, then EXTINGUISH) before it
    private void step(LivingEntity living, DamageSystem sys) {
        int was = frozen(living);
        boolean effect = living.hasEffect(PotionEffect.FREEZING);
        List<Vec> snow = powderSnow(living);
        if (was == 0 && !effect && snow.isEmpty()) return;
        DamageSnapshot snap = DamageSnapshot.of(living, this);
        DamageContext ctx = sys.contextFor(snap);
        FreezeConfig cfg = ctx.typeConfig() instanceof FreezeConfig f ? f : null;
        if (!DamageSystem.typeEnabled(ctx) || cfg == null) {
            if (was > 0) set(living, 0, 1, 0);
            return;
        }
        int max = or(cfg.ticksToFreeze(ctx), 140);
        int ticks = was;
        boolean inSnow = !snow.isEmpty();
        if (inSnow && canFreeze(living)) ticks = Math.min(max, ticks + 1);
        if (effect && canFreeze(living)) ticks = Math.min(max, ticks + 1);
        if (inSnow && living.isOnFire()) {
            if (Boolean.TRUE.equals(cfg.fireMelts(ctx))) melt(sys, living, snow);
            living.setFireTicks(0);
        }
        if (!canFreeze(living) || !inSnow && !effect) ticks = Math.max(0, ticks - or(cfg.thawRate(ctx), 2));
        Double slow = cfg.slowdown(ctx);
        set(living, ticks, max, slow != null ? slow : 0.0);
        int interval = or(cfg.damageInterval(ctx), 40);
        if (interval > 0 && living.getAliveTicks() % interval == 0 && ticks >= max && canFreeze(living)) {
            Double amount = effect ? cfg.effectDamage(ctx) : ctx.baseAmount();
            float hit = amount != null ? amount.floatValue() : 1f;
            if (EXTRA_TYPES != null && EXTRA_TYPES.contains(living.getEntityType())) hit *= 5f;
            sys.apply(snap.withAmount(hit));
        }
    }

    private static int or(@Nullable Integer v, int fallback) { return v != null ? v : fallback; }

    /** {@code canFreeze}. */
    public static boolean canFreeze(LivingEntity living) {
        if (living instanceof Player p && p.getGameMode() == GameMode.SPECTATOR) return false;
        if (living.isOnFire()) return false;
        if (IMMUNE_TYPES != null && IMMUNE_TYPES.contains(living.getEntityType())) return false;
        if (IMMUNE_WEARABLES == null) return true;
        for (EquipmentSlot slot : ARMOR) {
            if (IMMUNE_WEARABLES.contains(living.getEquipment(slot).material())) return false;
        }
        return true;
    }

    private static List<Vec> powderSnow(LivingEntity living) {
        if (living.getInstance() == null) return List.of();
        List<Vec> cells = new ArrayList<>();
        var box = living.getBoundingBox();
        var at = living.getPosition();
        MechanicsWorld world = MechanicsWorld.viewed(living);
        var it = box.contract(2 * BlockContact.VANILLA_INSET, 2 * BlockContact.VANILLA_INSET, 2 * BlockContact.VANILLA_INSET).getBlocks(at);
        while (it.hasNext()) {
            var p = it.next();
            Block block = world.getBlock(p.blockX(), p.blockY(), p.blockZ(), Block.Getter.Condition.TYPE);
            if (block != null && block.compare(Block.POWDER_SNOW)) cells.add(new Vec(p.blockX(), p.blockY(), p.blockZ()));
        }
        return cells;
    }

    // PowderSnowBlock's runBefore(EXTINGUISH): destroyBlock without drops
    private static void melt(DamageSystem sys, LivingEntity living, List<Vec> cells) {
        MechanicsWorld world = MechanicsWorld.of(living);
        for (Vec cell : cells) {
            world.setBlock(cell, Block.AIR);
            Fx.play(sys.services(), Fx.BLOCK_MELT, FxContext.at(world, cell).withDetail(Block.POWDER_SNOW));
        }
    }

    private static void set(LivingEntity living, int ticks, int max, double slowdown) {
        living.getEntityMeta().setTickFrozen(ticks);
        AttributeInstance speed = living.getAttribute(Attribute.MOVEMENT_SPEED);
        double amount = ticks > 0 ? -slowdown * Math.min(ticks, max) / (double) max : 0.0;
        Double slowed = living.getTag(SLOWED);
        if (slowed != null && slowed == amount) return;
        speed.removeModifier(SLOW);
        if (ticks > 0) {
            speed.addModifier(new AttributeModifier(SLOW, (float) amount, AttributeOperation.ADD_VALUE));
            living.setTag(SLOWED, amount);
        } else {
            living.removeTag(SLOWED);
        }
    }
}
