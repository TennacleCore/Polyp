package io.github.term4.polyp.mechanics.attack;

import io.github.term4.polyp.Services;
import io.github.term4.polyp.api.event.attack.RiptideEvent;
import io.github.term4.polyp.fx.Fx;
import io.github.term4.polyp.fx.FxContext;
import io.github.term4.polyp.item.Enchants;
import io.github.term4.polyp.tracking.motion.MotionTracker;
import io.github.term4.polyp.util.geometry.Aabb;
import io.github.term4.polyp.world.MechanicsWorld;
import io.github.term4.polyp.world.WorldPolicy;
import net.kyori.adventure.key.Key;
import net.minestom.server.coordinate.Pos;
import net.minestom.server.coordinate.Vec;
import net.minestom.server.entity.Entity;
import net.minestom.server.entity.GameMode;
import net.minestom.server.entity.LivingEntity;
import net.minestom.server.entity.Player;
import net.minestom.server.event.EventDispatcher;
import net.minestom.server.entity.EquipmentSlot;
import net.minestom.server.entity.PlayerHand;
import net.minestom.server.event.item.PlayerCancelItemUseEvent;
import net.minestom.server.event.player.PlayerUseItemEvent;
import net.minestom.server.item.ItemStack;
import net.minestom.server.sound.SoundEvent;
import net.minestom.server.tag.Tag;
import org.jetbrains.annotations.Nullable;

/** {@code TridentItem} with Riptide: the client launches itself; the server runs the spin that hits what it touches. */
public final class Riptide {

    private Riptide() {}

    public static final Key KEY = Key.key("minecraft:riptide");
    private static final int USE_TICKS = 72000;

    private record Spin(long until, float damage, RiptideConfig.SpinHit onHit) {}

    private static final Tag<Spin> SPIN = Tag.Transient("polyp:riptide-spin");

    public static boolean spinning(Entity entity) {
        return entity.hasTag(SPIN);
    }

    /** {@code autoSpinAttackDmg}: the spin hit's base in place of the attack damage attribute. */
    public static @Nullable Float spinDamage(Entity entity) {
        Spin spin = entity.getTag(SPIN);
        return spin != null ? spin.damage() : null;
    }

    /** {@code TridentItem.use}. */
    public static void onUse(PlayerUseItemEvent event, RiptideConfig config) {
        ItemStack item = event.getItemStack();
        if (Enchants.level(item, KEY) > 0 && !config.canDraw().test(event.getPlayer(), item)) {
            event.setCancelled(true);
            return;
        }
        if (event.getItemUseTime() <= 0) event.setItemUseTime(USE_TICKS);
    }

    /** {@code TridentItem.releaseUsing}. Throwing an unenchanted one is not built. */
    public static void onRelease(PlayerCancelItemUseEvent event, RiptideConfig config, Services services) {
        ItemStack item = event.getItemStack();
        int level = Enchants.level(item, KEY);
        Player player = event.getPlayer();
        if (level <= 0 || event.getUseDuration() < config.minDrawTicks()) return;
        if (!config.canRelease().test(player, item)) return;
        RiptideEvent spin = new RiptideEvent(player, item, level, config.spinTicks(), config.spinDamage());
        EventDispatcher.call(spin);
        if (spin.isCancelled()) return;
        event.setRiptideSpinAttack(true);
        var durability = services.durability();
        if (durability != null && config.wear() != 0) {
            durability.damageWithoutBreaking(player, event.getHand() == PlayerHand.MAIN ? EquipmentSlot.MAIN_HAND : EquipmentSlot.OFF_HAND, config.wear());
        }
        player.setTag(SPIN, new Spin((long) player.getAliveTicks() + spin.spinTicks(), spin.spinDamage(), config.onSpinHit()));
        SoundEvent sound = config.sound().apply(level);
        if (sound != null) Fx.play(services, Fx.RIPTIDE, FxContext.of(player).withDetail(sound));
    }

    /** {@code checkAutoSpinAttack}: the first body in the move's box takes the spin hit, and the spin ends. */
    public static void tick(Player player, AttackSystem attacks) {
        Spin spin = player.getTag(SPIN);
        if (spin == null) return;
        if (player.getAliveTicks() >= spin.until() || player.isDead()) {
            end(player);
            return;
        }
        Entity hit = touched(player);
        if (hit != null && spin.onHit().onHit(player, hit, attacks)) end(player);
    }

    private static void end(Player player) {
        player.removeTag(SPIN);
        player.refreshActiveHand(false, false, false);
    }

    private static @Nullable Entity touched(Player player) {
        Pos now = player.getPosition();
        Vec moved = MotionTracker.positionDelta(player);
        Aabb box = Aabb.of(player.getBoundingBox(), now, 0);
        Aabb swept = new Aabb(Math.min(box.minX(), box.minX() - moved.x()), Math.min(box.minY(), box.minY() - moved.y()),
                Math.min(box.minZ(), box.minZ() - moved.z()), Math.max(box.maxX(), box.maxX() - moved.x()),
                Math.max(box.maxY(), box.maxY() - moved.y()), Math.max(box.maxZ(), box.maxZ() - moved.z()));
        for (Entity entity : MechanicsWorld.of(player).nearbyEntities(now, 4.0 + moved.length())) {
            if (entity == player || !(entity instanceof LivingEntity living) || living.isDead()) continue;
            if (entity instanceof Player p && p.getGameMode() == GameMode.SPECTATOR) continue;
            if (!WorldPolicy.canAffect(player, entity)) continue;
            Aabb theirs = Aabb.of(entity.getBoundingBox(), entity.getPosition(), 0);
            if (theirs.minX() < swept.maxX() && theirs.maxX() > swept.minX() && theirs.minY() < swept.maxY()
                    && theirs.maxY() > swept.minY() && theirs.minZ() < swept.maxZ() && theirs.maxZ() > swept.minZ()) {
                return entity;
            }
        }
        return null;
    }
}
