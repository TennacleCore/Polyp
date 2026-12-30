package io.github.term4.polyp.mechanics.movement;

import io.github.term4.polyp.MechanicsKeys;
import io.github.term4.polyp.Polyp;
import io.github.term4.polyp.Services;
import io.github.term4.polyp.config.FieldValue;
import io.github.term4.polyp.fx.Fx;
import io.github.term4.polyp.fx.FxContext;
import io.github.term4.polyp.mechanics.damage.DamageSnapshot;
import io.github.term4.polyp.mechanics.damage.types.fall.FallDamage;
import io.github.term4.polyp.mechanics.damage.types.fall.FlyIntoWallDamage;
import io.github.term4.polyp.mechanics.durability.DurabilitySystem;
import io.github.term4.polyp.mechanics.movement.GlideConfig.GlideContext;
import io.github.term4.polyp.tracking.motion.MotionTracker;
import io.github.term4.polyp.util.BlockContact;
import io.github.term4.polyp.util.tick.TickContext;
import io.github.term4.polyp.util.tick.TickPhase;
import io.github.term4.polyp.util.tick.TickSystem;
import net.minestom.server.component.DataComponents;
import net.minestom.server.entity.EquipmentSlot;
import net.minestom.server.entity.Player;
import net.minestom.server.event.EventFilter;
import net.minestom.server.event.EventNode;
import net.minestom.server.event.player.PlayerStartFlyingWithElytraEvent;
import net.minestom.server.event.trait.PlayerEvent;
import net.minestom.server.instance.block.Block;
import net.minestom.server.item.ItemStack;
import net.minestom.server.item.component.Equippable;
import net.minestom.server.potion.PotionEffect;
import net.minestom.server.tag.Tag;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.atomic.AtomicBoolean;

/** 26 {@code tryToStartFallFlying} and {@code updateFallFlying} server rules, under {@link GlideConfig}. */
public final class Gliding {

    private static final Tag<Integer> TICKS = Tag.Transient("polyp:glide-ticks");
    private static final AtomicBoolean TICK_HOOK = new AtomicBoolean();

    private Gliding() {}

    public static void install(Polyp polyp) {
        EventNode<@NotNull PlayerEvent> node = EventNode.type("polyp:gliding", EventFilter.PLAYER);
        // Minestom sets the flag on the client's word alone
        node.addListener(PlayerStartFlyingWithElytraEvent.class, e -> {
            Player p = e.getPlayer();
            GlideConfig cfg = config(p);
            if (cfg != null && !mayStart(p, cfg)) p.setFlyingWithElytra(false);
        });
        polyp.install(node);
        if (TICK_HOOK.compareAndSet(false, true)) TickSystem.register(TickPhase.DEFAULT, Gliding::tick);
    }

    public static boolean mayStart(Player p, GlideConfig cfg) {
        if (!canGlide(p, cfg)) return false;
        return FieldValue.resolve(cfg.startsInLiquid, new GlideContext(p), Boolean.FALSE) || !inLiquid(p);
    }

    public static boolean canGlide(Player p, GlideConfig cfg) {
        Boolean knob = FieldValue.resolve(cfg.canGlide, new GlideContext(p));
        if (knob != null) return knob;
        if (p.isOnGround() || p.getVehicle() != null || p.hasEffect(PotionEffect.LEVITATION)) return false;
        return !gliderSlots(p, cfg).isEmpty();
    }

    public static boolean glider(Player p, GlideConfig cfg, ItemStack item, EquipmentSlot slot) {
        Boolean knob = FieldValue.resolve(cfg.glider, new GlideContext(p, item, slot, 0));
        if (knob != null) return knob;
        if (!item.has(DataComponents.GLIDER)) return false;
        Equippable equippable = item.get(DataComponents.EQUIPPABLE);
        if (equippable == null || equippable.slot() != slot) return false;
        Services s = Polyp.getInstance().isInitialized() ? Polyp.getInstance().services() : null;
        DurabilitySystem durability = s != null ? s.durability() : null;
        if (durability != null) return !durability.nextWillBreak(p, item);
        return !DurabilitySystem.damageable(item)
                || item.get(DataComponents.DAMAGE, 0) < item.get(DataComponents.MAX_DAMAGE, 0) - 1;
    }

    private static List<EquipmentSlot> gliderSlots(Player p, GlideConfig cfg) {
        List<EquipmentSlot> slots = new ArrayList<>(1);
        for (EquipmentSlot slot : EquipmentSlot.values()) {
            if (glider(p, cfg, p.getEquipment(slot), slot)) slots.add(slot);
        }
        return slots;
    }

    private static boolean inLiquid(Player p) {
        return BlockContact.scan(p, b -> b.compare(Block.WATER) || b.compare(Block.LAVA));
    }

    private static @Nullable GlideConfig config(Player p) {
        Polyp polyp = Polyp.getInstance();
        return polyp.isInitialized() ? polyp.profiles().resolve(p, MechanicsKeys.GLIDE) : null;
    }

    private static void tick(TickContext ctx) {
        for (Player p : ctx.world().players()) {
            if (!ctx.owns(p)) continue;
            double lost = MotionTracker.takeGlideImpact(p);
            GlideConfig cfg = config(p);
            if (cfg == null || !p.isFlyingWithElytra()) {
                p.removeTag(TICKS);
                continue;
            }
            tick(p, cfg, lost);
        }
    }

    private static void tick(Player p, GlideConfig cfg, double lost) {
        GlideContext ctx = new GlideContext(p, ItemStack.AIR, null, lost);
        Double motY = MotionTracker.serverMotY(p, 0, true);
        if (motY != null && motY > -0.5) {
            FallDamage.capFallDistance(p, FieldValue.resolve(cfg.fallCap, ctx, 1.0).floatValue());
        }
        if (!canGlide(p, cfg) || BlockContact.climbing(p)) {
            p.setFlyingWithElytra(false);
            p.removeTag(TICKS);
            return;
        }
        int ticks = p.getTag(TICKS) != null ? p.getTag(TICKS) + 1 : 1;
        p.setTag(TICKS, ticks);
        int interval = FieldValue.resolve(cfg.wearInterval, ctx, 20);
        if (interval > 0 && ticks % interval == 0) wear(p, cfg, FieldValue.resolve(cfg.wear, ctx, 1));
        if (lost > 0) {
            float damage = FieldValue.resolve(cfg.wallDamage, ctx, (float) (lost * 10.0 - 3.0));
            Services s = Polyp.getInstance().services();
            if (damage > 0) {
                Fx.play(s, Fx.FLY_INTO_WALL, FxContext.of(p).withDetail(new Fx.Fall((int) damage, null)));
                if (s.damage() != null) s.damage().apply(DamageSnapshot.of(p, FlyIntoWallDamage.INSTANCE).withAmount(damage));
            }
        }
    }

    private static void wear(Player p, GlideConfig cfg, int amount) {
        DurabilitySystem durability = Polyp.getInstance().services().durability();
        if (durability == null || amount <= 0) return;
        List<EquipmentSlot> slots = gliderSlots(p, cfg);
        if (slots.isEmpty()) return;
        durability.damage(p, slots.get(ThreadLocalRandom.current().nextInt(slots.size())), amount);
    }
}
