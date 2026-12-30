package io.github.term4.polyp.mechanics.durability;

import io.github.term4.polyp.MechanicsKeys;
import io.github.term4.polyp.Polyp;
import io.github.term4.polyp.ScopedSystem;
import io.github.term4.polyp.api.event.item.ItemBreakEvent;
import io.github.term4.polyp.api.event.item.ItemWearEvent;
import io.github.term4.polyp.config.FieldValue;
import io.github.term4.polyp.fx.Fx;
import io.github.term4.polyp.fx.FxContext;
import io.github.term4.polyp.mechanics.damage.types.DamageType;
import io.github.term4.polyp.mechanics.durability.DurabilityConfig.DurabilityContext;
import net.minestom.server.MinecraftServer;
import net.minestom.server.component.DataComponents;
import net.minestom.server.entity.Entity;
import net.minestom.server.entity.EquipmentSlot;
import net.minestom.server.entity.LivingEntity;
import net.minestom.server.entity.Player;
import net.minestom.server.event.Event;
import net.minestom.server.event.EventDispatcher;
import net.minestom.server.event.EventNode;
import net.minestom.server.event.player.PlayerBlockBreakEvent;
import net.minestom.server.instance.block.Block;
import net.minestom.server.item.ItemStack;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.concurrent.ThreadLocalRandom;

/** Item wear: weapons on a landed hit, tools on a broken block, armor on a hit it takes, and whatever calls {@link #damage}. */
public final class DurabilitySystem extends ScopedSystem<DurabilityConfig> {

    private static final EquipmentSlot[] ARMOR = {EquipmentSlot.BOOTS, EquipmentSlot.LEGGINGS, EquipmentSlot.CHESTPLATE, EquipmentSlot.HELMET};

    /** The {@link Fx#ITEM_BREAK} detail. */
    public record Broken(ItemStack item, EquipmentSlot slot) {}

    private final EventNode<@NotNull Event> node;

    public DurabilitySystem(Polyp polyp, DurabilityConfig config) {
        super(polyp, MechanicsKeys.DURABILITY, config);
        this.node = EventNode.all("polyp:durability");
        // a guard registered after this node still cancels: read the verdict at end of tick
        node.addListener(PlayerBlockBreakEvent.class, e -> {
            Block block = e.getBlock();
            MinecraftServer.getSchedulerManager().scheduleEndOfTick(() -> {
                if (!e.isCancelled()) blockBroken(e.getPlayer(), block);
            });
        });
    }

    public EventNode<@NotNull Event> node() { return node; }

    /** Active by default; only an explicit {@code enabled(false)} disables. */
    public boolean enabled(@Nullable Entity subject) {
        return !Boolean.FALSE.equals(FieldValue.resolve(configFor(subject).enabled, new DurabilityContext(subject)));
    }

    public boolean consumes() { return true; }

    /** {@code hurtAndBreak}: negative repairs. */
    public void damage(LivingEntity holder, EquipmentSlot slot, int amount) {
        wear(holder, slot, amount, null, 0, null, true, Source.GIVEN);
    }

    /** {@code hurtWithoutBreaking}: stops one point short of breaking. */
    public void damageWithoutBreaking(LivingEntity holder, EquipmentSlot slot, int amount) {
        wear(holder, slot, amount, null, 0, null, false, Source.GIVEN);
    }

    /**
     * Mends up to {@code amount} points, past every wear rule (a repair is not wear); listeners see it as an
     * {@link ItemWearEvent} with a negative amount. Returns the points mended.
     */
    public int repair(LivingEntity holder, EquipmentSlot slot, int amount) {
        ItemStack item = holder.getEquipment(slot);
        int damage = item.get(DataComponents.DAMAGE, 0);
        if (amount <= 0 || damage <= 0 || !damageable(item) || !enabled(holder)) return 0;
        ItemWearEvent event = new ItemWearEvent(holder, slot, item, -Math.min(amount, damage));
        EventDispatcher.call(event);
        if (event.isCancelled() || event.amount() >= 0) return 0;
        int mended = Math.min(-event.amount(), damage);
        holder.setEquipment(slot, item.with(DataComponents.DAMAGE, damage - mended));
        return mended;
    }

    /** {@code nextDamageWillBreak}. */
    public boolean nextWillBreak(LivingEntity holder, ItemStack item) {
        if (!damageable(item)) return false;
        return item.get(DataComponents.DAMAGE, 0) >= breakPoint(holder, item, null) - 1;
    }

    /** A melee hit that landed on {@code target}. */
    public void attack(LivingEntity attacker, @Nullable Entity target) {
        if (!(target instanceof LivingEntity)) return;
        wear(attacker, EquipmentSlot.MAIN_HAND, 0, null, 0, null, true, Source.ATTACK);
    }

    public void blockBroken(Player player, Block block) {
        wear(player, EquipmentSlot.MAIN_HAND, 0, block, 0, null, true, Source.BLOCK);
    }

    /** A hit armor applies to, at its damage before armor. */
    public void armor(LivingEntity holder, float damage, @Nullable DamageType type) {
        for (EquipmentSlot slot : ARMOR) wear(holder, slot, 0, null, damage, type, true, Source.ARMOR);
    }

    /** {@code hurtHelmet}: something fell on it. */
    public void helmet(LivingEntity holder, float damage, @Nullable DamageType type) {
        wear(holder, EquipmentSlot.HELMET, 0, null, damage, type, true, Source.HELMET);
    }

    private enum Source { GIVEN, ATTACK, BLOCK, ARMOR, HELMET }

    private void wear(LivingEntity holder, EquipmentSlot slot, int amount, @Nullable Block block, float damage,
                      @Nullable DamageType type, boolean mayBreak, Source source) {
        ItemStack item = holder.getEquipment(slot);
        if (!damageable(item) || !enabled(holder)) return;
        DurabilityConfig cfg = configFor(holder);
        var ctx = new DurabilityContext(holder, item, slot, block, damage, type);
        if (!FieldValue.resolve(cfg.wears, ctx, Wear.notCreative(ctx))) return;
        amount = switch (source) {
            case ATTACK -> FieldValue.resolve(cfg.attackWear, ctx, Wear.weaponComponent(ctx));
            case BLOCK -> FieldValue.resolve(cfg.blockWear, ctx, Wear.toolComponent(ctx));
            case ARMOR -> FieldValue.resolve(cfg.armorWear, ctx, Wear.armorQuarter(ctx));
            case HELMET -> FieldValue.resolve(cfg.helmetWear, ctx, Wear.armorQuarter(ctx));
            case GIVEN -> amount;
        };
        if (amount == 0) return;
        ItemWearEvent event = new ItemWearEvent(holder, slot, item, amount);
        EventDispatcher.call(event);
        if (event.isCancelled() || event.amount() == 0) return;
        amount = event.amount();
        if (amount > 0) {
            double ignore = FieldValue.resolve(cfg.ignoreChance, ctx, Wear.unbreaking(ctx));
            if (ignore > 0) {
                ThreadLocalRandom r = ThreadLocalRandom.current();
                int kept = 0;
                for (int i = 0; i < amount; i++) if (r.nextDouble() >= ignore) kept++;
                amount = kept;
                if (amount == 0) return;
            }
        }
        int breakAt = breakPoint(holder, item, cfg);
        int next = Math.max(0, item.get(DataComponents.DAMAGE, 0) + amount);
        if (!mayBreak) next = Math.min(next, breakAt - 1);
        if (next < breakAt) {
            holder.setEquipment(slot, item.with(DataComponents.DAMAGE, Math.min(next, item.get(DataComponents.MAX_DAMAGE))));
            return;
        }
        // 1.8 resets what is left of a stack; modern never stacks a damageable item
        holder.setEquipment(slot, item.amount() > 1 ? item.withAmount(item.amount() - 1).with(DataComponents.DAMAGE, 0) : ItemStack.AIR);
        Fx.play(services(), Fx.ITEM_BREAK, FxContext.of(holder).withDetail(new Broken(item, slot)));
        EventDispatcher.call(new ItemBreakEvent(holder, slot, item));
    }

    // the damage value an item breaks at
    private int breakPoint(LivingEntity holder, ItemStack item, @Nullable DurabilityConfig cfg) {
        if (cfg == null) cfg = configFor(holder);
        int max = item.get(DataComponents.MAX_DAMAGE, 0);
        var ctx = new DurabilityContext(holder, item, null, null, 0, null);
        return FieldValue.resolve(cfg.breaksPastMax, ctx, Boolean.FALSE) ? max + 1 : max;
    }

    /** {@code isDamageableItem}. */
    public static boolean damageable(@Nullable ItemStack item) {
        return item != null && !item.isAir() && item.has(DataComponents.MAX_DAMAGE) && !item.has(DataComponents.UNBREAKABLE);
    }

    /** Installs the system active (a per-scope {@code MechanicsProfile.durability} config can disable it). */
    public static DurabilitySystem install(Polyp polyp) {
        return install(polyp, DurabilityConfig.builder().build());
    }

    public static DurabilitySystem install(Polyp polyp, DurabilityConfig cfg) {
        return polyp.installModule(new DurabilitySystem(polyp, cfg));
    }
}
