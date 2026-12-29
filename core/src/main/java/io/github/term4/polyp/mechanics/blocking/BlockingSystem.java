package io.github.term4.polyp.mechanics.blocking;

import net.minestom.server.property.ServerProperties;
import net.minestom.server.entity.attribute.Attribute;
import net.minestom.server.coordinate.Vec;
import io.github.term4.polyp.tracking.motion.MotionTracker;
import io.github.term4.polyp.mechanics.knockback.KnockbackSystem;
import io.github.term4.polyp.MechanicsKeys;
import io.github.term4.polyp.ScopedSystem;
import io.github.term4.polyp.Polyp;
import io.github.term4.polyp.Services;
import io.github.term4.polyp.api.event.blocking.BlockingDamageEvent;
import io.github.term4.polyp.api.event.blocking.BlockingStartEvent;
import io.github.term4.polyp.api.event.blocking.BlockingStopEvent;
import io.github.term4.polyp.mechanics.blocking.BlockingConfigResolver.BlockingContext;
import io.github.term4.polyp.mechanics.blocking.BlockingConfigResolver.ResolvedBlocking;
import io.github.term4.polyp.mechanics.damage.DamageConfigResolver.DamageContext;
import io.github.term4.polyp.mechanics.damage.DamageSystem;
import net.minestom.server.component.DataComponents;
import net.minestom.server.entity.Entity;
import net.minestom.server.entity.LivingEntity;
import net.minestom.server.entity.Player;
import net.minestom.server.entity.PlayerHand;
import net.minestom.server.event.EventDispatcher;
import net.minestom.server.event.EventFilter;
import net.minestom.server.event.EventNode;
import net.minestom.server.event.item.PlayerCancelItemUseEvent;
import net.minestom.server.event.item.PlayerFinishItemUseEvent;
import net.minestom.server.event.player.PlayerUseItemEvent;
import net.minestom.server.event.trait.PlayerEvent;
import net.minestom.server.entity.EquipmentSlot;
import net.minestom.server.item.ItemStack;
import net.minestom.server.item.component.BlocksAttacks;
import net.minestom.server.item.component.Weapon;
import io.github.term4.polyp.fx.Fx;
import io.github.term4.polyp.fx.FxContext;
import io.github.term4.polyp.mechanics.attribute.defense.ProtectionCategory;
import io.github.term4.polyp.mechanics.cooldown.CooldownSystem;
import io.github.term4.polyp.mechanics.durability.DurabilitySystem;
import net.minestom.server.tag.Tag;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/**
 * Item blocking (sword block / shield) - a thin damage hook over the scope {@link BlockingConfig}. An item blocks when
 * its material is configured blockable and it isn't opted out via {@link #BLOCKABLE}; the server is "blocking" while
 * {@link Player#isUsingItem()}. The reduction is applied before armor (vanilla order) by {@link DamageSystem#apply} via
 * {@link #reduce}; <em>how</em> is the resolved {@link BlockingBehavior}'s call.
 *
 * <p>The {@code blocks_attacks} component is the CLIENT's prediction trigger, not the server's authorization - a 1.8
 * profile marks every sword blockable and none of them carry it. Modern clients need it in their VIEW to predict the
 * raise (the compat layer stamps it per-viewer, honouring the opt-out); 1.8 clients block natively. Movement slowdown
 * is client-predicted, nothing applied server-side.
 */
public final class BlockingSystem extends ScopedSystem<BlockingConfig> {

    /** Per-item opt-out: absent = blockable, {@code false} = opted out (never enters the block state, never affects damage). */
    public static final Tag<Boolean> BLOCKABLE = Tag.Boolean("polyp:blockable");

    private final Services services;
    private final EventNode<@NotNull PlayerEvent> node;

    public BlockingSystem(Polyp polyp, BlockingConfig config) {
        super(polyp, MechanicsKeys.BLOCKING, config);
        this.services = polyp.services();
        this.node = EventNode.type("polyp:blocking", EventFilter.PLAYER);
        node.addListener(PlayerUseItemEvent.class, this::onUse);
        node.addListener(PlayerCancelItemUseEvent.class, e -> onStopUsing(e.getPlayer(), e.getHand(), e.getItemStack()));
        node.addListener(PlayerFinishItemUseEvent.class, e -> onStopUsing(e.getPlayer(), e.getHand(), e.getItemStack()));
    }

    /** Vanilla's hold-forever use time for a raised block (what Minestom grants a {@code blocks_attacks} item). */
    private static final int BLOCK_USE_TICKS = 72000;

    private void onUse(PlayerUseItemEvent e) {
        ItemStack item = e.getItemStack();
        Player player = e.getPlayer();
        CooldownSystem cooldowns = services.cooldowns();
        if (cooldowns != null && cooldowns.isOnCooldown(player, item.material()) && blockable(item, configFor(player))) {
            e.setItemUseTime(0);
            return;
        }
        if (!blockable(item, configFor(player))) {
            // a component item we won't block (opted out / not configured) - no phantom block
            if (item.has(DataComponents.BLOCKS_ATTACKS)) e.setItemUseTime(0);
            return;
        }
        BlockingStartEvent start = new BlockingStartEvent(player, e.getHand(), item);
        EventDispatcher.call(start);
        if (start.isCancelled()) {
            e.setItemUseTime(0);
            return;
        }
        // Minestom only grants a use time to a blocks_attacks item, so an unstamped-but-configured sword starts here;
        // the already-using guard mirrors UseItemListener's, so an off-hand use can't open a second block
        if (e.getItemUseTime() <= 0 && !player.isUsingItem()) e.setItemUseTime(BLOCK_USE_TICKS);
    }

    private void onStopUsing(Player player, PlayerHand hand, ItemStack item) {
        if (blockable(item, configFor(player))) {
            EventDispatcher.call(new BlockingStopEvent(player, hand, item));
        }
    }

    private boolean blockable(ItemStack item, @Nullable BlockingConfig cfg) {
        return !Boolean.FALSE.equals(item.getTag(BLOCKABLE)) && cfg != null && cfg.blocks(item.material());
    }

    public EventNode<@NotNull PlayerEvent> node() { return node; }

    /** Whether {@code player} is currently raising a blockable item (use-state only; the per-hit gates live in {@link #reduce}). */
    public boolean isBlocking(Player player) {
        if (!player.isUsingItem()) return false;
        PlayerHand hand = player.getItemUseHand();
        return hand != null && blockable(player.getItemInHand(hand), configFor(player));
    }

    /** A hit after the block; {@code item} is what blocked it, or null when nothing did. */
    public record Block(float amount, @Nullable ItemStack item, boolean fullBlockLands) {
        public boolean blocked() { return item != null; }
        /** Taken whole by a block that ends the hit. */
        public boolean endsHit() { return item != null && amount <= 0 && !fullBlockLands; }
    }

    /**
     * Reduces a blocked hit: unchanged if the victim isn't blocking, the item isn't blockable in scope, or the behavior
     * declines; else fires {@link BlockingDamageEvent}. Never increases it.
     */
    public Block reduce(LivingEntity victim, DamageContext damage, float amount) {
        Block none = new Block(amount, null, true);
        if (amount < 0 || !(victim instanceof Player p) || !p.isUsingItem()) return none;
        PlayerHand hand = p.getItemUseHand();
        if (hand == null) return none;
        ItemStack item = p.getItemInHand(hand);
        BlockingConfig cfg = configFor(p);
        if (!blockable(item, cfg)) return none;

        BlockingContext ctx = new BlockingContext(p, item, hand, damage, services);
        ResolvedBlocking r = BlockingConfigResolver.resolve(cfg, ctx);
        if (!r.enabled()) return none;
        // LivingEntity.applyItemBlocking: would it block a 1, then take the 0 whole
        if (amount == 0) {
            if (!r.blocksZeroDamage() || r.behavior().apply(ctx, r, 1f) >= 1f) return none;
            return new Block(0f, item, r.fullBlockLands());
        }

        float reduced = r.behavior().apply(ctx, r, amount);
        if (reduced >= amount) return none;
        BlockingDamageEvent ev = new BlockingDamageEvent(p, damage.snap().source(), amount, reduced,
                damage.snap().minecraftType());
        EventDispatcher.call(ev);
        if (ev.isCancelled()) return none;
        wear(p, hand, item, amount - reduced);
        if (!damage.snap().type().protectionCategories().contains(ProtectionCategory.PROJECTILE)
                && damage.snap().source() instanceof LivingEntity attacker) {
            disable(p, item, attacker);
            if (reduced > 0 && r.partialBlockPush() != null) pushTowards(p, attacker, r.partialBlockPush());
        }
        return new Block(reduced, item, r.fullBlockLands());
    }

    // LivingEntity.knockback(power, defender - attacker): its minus sign pulls the defender in
    private void pushTowards(Player defender, LivingEntity attacker, double power) {
        KnockbackSystem knockback = services.knockback();
        power *= 1.0 - defender.getAttributeValue(Attribute.KNOCKBACK_RESISTANCE);
        if (knockback == null || power <= 0) return;
        double dx = defender.getPosition().x() - attacker.getPosition().x();
        double dz = defender.getPosition().z() - attacker.getPosition().z();
        if (dx * dx + dz * dz < 1.0E-5) return;
        Vec dir = new Vec(dx, 0, dz).normalize().mul(power);
        Vec v = MotionTracker.trackedMotion(defender);
        Vec pushed = new Vec(v.x() / 2 - dir.x(), MotionTracker.onGround(defender) ? Math.min(0.4, v.y() / 2 + power) : v.y(),
                v.z() / 2 - dir.z());
        knockback.deliver(defender, pushed.mul(ServerProperties.SERVER_TICKS_PER_SECOND.get()));
    }

    // BlocksAttacks.hurtBlockingItem
    private void wear(Player p, PlayerHand hand, ItemStack item, float blocked) {
        BlocksAttacks block = item.get(DataComponents.BLOCKS_ATTACKS);
        DurabilitySystem durability = services.durability();
        if (block == null || durability == null) return;
        BlocksAttacks.ItemDamageFunction fn = block.itemDamage();
        int wear = blocked < fn.threshold() ? 0 : (int) Math.floor(fn.base() + fn.factor() * blocked);
        if (wear > 0) durability.damage(p, hand == PlayerHand.MAIN ? EquipmentSlot.MAIN_HAND : EquipmentSlot.OFF_HAND, wear);
    }

    // Player.blockUsingItem: the attacker's main-hand weapon.disable_blocking_for_seconds x the shield's scale
    private void disable(Player p, ItemStack item, LivingEntity attacker) {
        BlocksAttacks block = item.get(DataComponents.BLOCKS_ATTACKS);
        Weapon weapon = attacker.getItemInMainHand().get(DataComponents.WEAPON);
        if (block == null || weapon == null) return;
        float seconds = weapon.disableBlockingForSeconds() * block.disableCooldownScale();
        int ticks = seconds > 0f ? Math.round(seconds * 20.0F) : 0;
        if (ticks <= 0) return;
        CooldownSystem cooldowns = services.cooldowns();
        if (cooldowns != null) cooldowns.arm(p, item.material(), ticks);
        p.clearItemUse();
        if (block.disableSound() != null) {
            Fx.play(services, Fx.SHIELD_DISABLE, FxContext.of(p).withDetail(block.disableSound()));
        }
    }

    /** The blocking item's own block sound, for a block a fresh hit met. */
    public void playBlocked(Player defender, ItemStack item) {
        BlocksAttacks block = item.get(DataComponents.BLOCKS_ATTACKS);
        if (block != null && block.blockSound() != null) {
            Fx.play(services, Fx.SHIELD_BLOCK, FxContext.of(defender).withDetail(block.blockSound()));
        }
    }

    /** Installs the system with an empty config (nothing blocks until a scope/install config marks materials blockable). */
    public static BlockingSystem install(Polyp polyp) {
        return install(polyp, BlockingConfig.builder().build());
    }

    public static BlockingSystem install(Polyp polyp, BlockingConfig cfg) {
        return polyp.installModule(new BlockingSystem(polyp, cfg));
    }
}
