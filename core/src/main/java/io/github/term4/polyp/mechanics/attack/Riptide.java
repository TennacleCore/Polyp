package io.github.term4.polyp.mechanics.attack;

import io.github.term4.polyp.Services;
import io.github.term4.polyp.fx.Fx;
import io.github.term4.polyp.fx.FxContext;
import io.github.term4.polyp.item.Enchants;
import io.github.term4.polyp.tracking.motion.MotionTracker;
import io.github.term4.polyp.util.BlockContact;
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
import net.minestom.server.event.item.PlayerCancelItemUseEvent;
import net.minestom.server.event.player.PlayerUseItemEvent;
import net.minestom.server.item.ItemStack;
import net.minestom.server.item.Material;
import net.minestom.server.sound.SoundEvent;
import net.minestom.server.tag.Tag;
import org.jetbrains.annotations.Nullable;

/** {@code TridentItem} with Riptide: the client launches itself; the server runs the 20-tick spin that hits the first body it touches. */
public final class Riptide {

    private Riptide() {}

    public static final Key KEY = Key.key("minecraft:riptide");
    private static final int THROW_THRESHOLD_TICKS = 10;
    private static final int USE_TICKS = 72000;
    private static final int SPIN_TICKS = 20;
    public static final float SPIN_DAMAGE = 8.0F;
    private static final SoundEvent[] SOUNDS = {
            SoundEvent.ITEM_TRIDENT_RIPTIDE_1, SoundEvent.ITEM_TRIDENT_RIPTIDE_2, SoundEvent.ITEM_TRIDENT_RIPTIDE_3};

    private static final Tag<Long> SPIN_UNTIL = Tag.Transient("polyp:riptide-until");

    public static boolean spinning(Entity entity) {
        return entity.hasTag(SPIN_UNTIL);
    }

    /** {@code autoSpinAttackDmg}: the spin hit's base in place of the attack damage attribute. */
    public static @Nullable Float spinDamage(Entity entity) {
        return spinning(entity) ? SPIN_DAMAGE : null;
    }

    /** {@code TridentItem.use}: a riptide trident only draws back in water or rain. */
    public static void onUse(PlayerUseItemEvent event) {
        ItemStack item = event.getItemStack();
        if (item.material() != Material.TRIDENT) return;
        if (Enchants.level(item, KEY) > 0 && !inWaterOrRain(event.getPlayer())) {
            event.setCancelled(true);
            return;
        }
        if (event.getItemUseTime() <= 0) event.setItemUseTime(USE_TICKS);
    }

    /** {@code TridentItem.releaseUsing}: held 10 ticks, wet, not riding. Throwing an unenchanted one is not built. */
    public static void onRelease(PlayerCancelItemUseEvent event, Services services) {
        ItemStack item = event.getItemStack();
        int level = Enchants.level(item, KEY);
        Player player = event.getPlayer();
        if (item.material() != Material.TRIDENT || level <= 0 || event.getUseDuration() < THROW_THRESHOLD_TICKS) return;
        if (!inWaterOrRain(player) || player.getVehicle() != null) return;
        event.setRiptideSpinAttack(true);
        player.setTag(SPIN_UNTIL, (long) player.getAliveTicks() + SPIN_TICKS);
        SoundEvent sound = SOUNDS[Math.min(level, SOUNDS.length) - 1];
        Fx.play(services, Fx.RIPTIDE, FxContext.of(player).withDetail(sound));
    }

    /** {@code checkAutoSpinAttack}: the first body in the move's box takes the spin hit, and the spin ends. */
    public static void tick(Player player, AttackSystem attacks) {
        Long until = player.getTag(SPIN_UNTIL);
        if (until == null) return;
        if (player.getAliveTicks() >= until || player.isDead()) {
            end(player);
            return;
        }
        Entity hit = touched(player);
        if (hit == null) return;
        attacks.apply(new AttackSnapshot(player, hit, null));
        end(player);
    }

    private static void end(Player player) {
        player.removeTag(SPIN_UNTIL);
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

    // Entity.isInWaterOrRain; the biome's precipitation is not read
    static boolean inWaterOrRain(Player player) {
        if (BlockContact.inWater(player)) return true;
        if (player.getInstance() == null || player.getInstance().getWeather().rainLevel() <= 0) return false;
        MechanicsWorld world = MechanicsWorld.of(player);
        Pos head = player.getPosition();
        int top = world.instance().getCachedDimensionType().minY() + world.instance().getCachedDimensionType().height();
        for (int y = head.blockY() + 2; y < top; y++) {
            var block = world.getBlock(head.blockX(), y, head.blockZ());
            if (block.registry().isSolid() || block.registry().isLiquid()) return false;
        }
        return true;
    }
}
