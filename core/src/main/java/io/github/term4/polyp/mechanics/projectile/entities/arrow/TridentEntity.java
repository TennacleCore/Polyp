package io.github.term4.polyp.mechanics.projectile.entities.arrow;

import io.github.term4.polyp.api.event.projectile.TridentReturnEvent;
import io.github.term4.polyp.config.FieldValue;
import io.github.term4.polyp.entity.DroppedItemEntity;
import io.github.term4.polyp.fx.Fx;
import io.github.term4.polyp.fx.FxContext;
import io.github.term4.polyp.item.Enchants;
import io.github.term4.polyp.mechanics.attribute.catalog.enchant.Loyalty;
import io.github.term4.polyp.mechanics.projectile.ProjectileConfigResolver.ProjectileContext;
import io.github.term4.polyp.mechanics.projectile.ProjectileConfigResolver.ResolvedHit;
import io.github.term4.polyp.mechanics.projectile.ProjectileSnapshot;
import io.github.term4.polyp.mechanics.projectile.types.ProjectileTypeConfig;
import io.github.term4.polyp.world.MechanicsWorld;
import net.kyori.adventure.key.Key;
import net.minestom.server.component.DataComponents;
import net.minestom.server.coordinate.Pos;
import net.minestom.server.coordinate.Vec;
import net.minestom.server.entity.Entity;
import net.minestom.server.entity.EntityType;
import net.minestom.server.entity.GameMode;
import net.minestom.server.entity.LivingEntity;
import net.minestom.server.entity.Player;
import net.minestom.server.event.EventDispatcher;
import net.minestom.server.entity.metadata.projectile.AbstractArrowMeta;
import net.minestom.server.entity.metadata.projectile.ThrownTridentMeta;
import net.minestom.server.item.ItemStack;
import net.minestom.server.item.component.EnchantmentList;
import net.minestom.server.property.ServerProperties;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.concurrent.ThreadLocalRandom;

/** {@code ThrownTrident}: flat damage, strikes one body then recoils, and with {@code homing} flies back to its thrower. */
public class TridentEntity extends ArrowEntity {

    // ThrownTrident.tick: grounded this long counts as struck, so a stuck trident starts home
    private static final int GROUNDED_STRIKE = 4;
    private static final double TPS = ServerProperties.SERVER_TICKS_PER_SECOND.get();

    private final ProjectileTypeConfig.@Nullable Homing homing;
    private final Vec recoil;
    private boolean struck;
    private boolean returning;
    private boolean stays;
    private int groundedTicks;

    public TridentEntity(@Nullable Entity shooter, @NotNull EntityType entityType,
                         ProjectileSnapshot snap, ProjectileTypeConfig effectiveConfig) {
        super(shooter, entityType, snap, effectiveConfig);
        ProjectileContext ctx = ProjectileContext.of(snap, services());
        this.homing = FieldValue.resolve(effectiveConfig.homing, ctx);
        this.recoil = FieldValue.resolve(effectiveConfig.hitRecoil, ctx, Vec.ONE);
        ItemStack item = snap.item();
        if (item != null && !item.isAir()) {
            setPickupItem(item);
            if (getEntityMeta() instanceof ThrownTridentMeta meta) {
                meta.setLoyaltyLevel((byte) Math.min(127, Enchants.level(item, Loyalty.KEY)));
                meta.setHasEnchantmentGlint(glint(item));
            }
        }
    }

    private static boolean glint(ItemStack item) {
        Boolean pinned = item.get(DataComponents.ENCHANTMENT_GLINT_OVERRIDE);
        if (pinned != null) return pinned;
        EnchantmentList list = item.get(DataComponents.ENCHANTMENTS);
        return list != null && !list.enchantments().isEmpty();
    }

    public boolean returning() { return returning; }

    @Override
    public void setPickup(Pickup pickup) {
        super.setPickup(pickup);
        if (homing != null && pickup == Pickup.ALLOWED) setStuckDespawnTicks(-1); // tickDespawn skipped
    }

    @Override
    protected float hitDamage(ResolvedHit hit, @NotNull Entity target) { return (float) hit.damage(); }

    @Override
    protected boolean canHit(@NotNull Entity entity) { return !struck && super.canHit(entity); }

    // landed or refused, the trident takes the same REVERSE recoil
    @Override
    protected boolean onHit(@NotNull Entity target) {
        Vec before = velocityBt;
        boolean removed = super.onHit(target);
        struck = true;
        if (!removed && !isRemoved()) {
            setVelocity(before.mul(recoil).mul(TPS));
            setDeflected();
        }
        return removed;
    }

    @Override
    protected void onImpact(@Nullable Entity hitEntity) {
        if (hitEntity instanceof LivingEntity) Fx.play(services(), hitSound(), FxContext.of(this));
    }

    @Override
    protected Key hitSound() { return Fx.TRIDENT_HIT; }

    @Override
    protected Key groundSound() { return Fx.TRIDENT_HIT_GROUND; }

    @Override
    protected boolean noPhysics() { return returning; }

    @Override
    protected boolean collectable() { return isStuck() || returning; }

    @Override
    protected boolean mayCollect(Player p) { return shooter == null || p == shooter; }

    // ThrownTrident.tick: the return runs before this tick's move
    @Override
    protected void beforeStep() {
        if (groundedTicks > GROUNDED_STRIKE) struck = true;
        if (homing != null && !stays && (struck || returning) && shooter != null) home(homing, shooter);
    }

    @Override
    protected void updateProjectile(long time) {
        groundedTicks = isStuck() ? groundedTicks + 1 : 0;
        super.updateProjectile(time);
    }

    private void home(ProjectileTypeConfig.Homing h, Entity owner) {
        if (!ownerCanTakeIt(owner)) {
            if (pickup() == Pickup.ALLOWED) {
                ThreadLocalRandom r = ThreadLocalRandom.current();
                DroppedItemEntity.spawn(MechanicsWorld.of(this), getPosition().add(0, 0.1, 0),
                        new Vec(r.nextDouble() * 0.2 - 0.1, 0.2, r.nextDouble() * 0.2 - 0.1), pickupItem(), null, 10);
            }
            remove();
            return;
        }
        Pos eye = owner.getPosition().add(0, owner.getEyeHeight(), 0);
        if (!(owner instanceof Player) && getPosition().distance(eye) < owner.getBoundingBox().width() + 1.0) {
            remove();
            return;
        }
        if (!returning) {
            TridentReturnEvent event = new TridentReturnEvent(this, owner);
            EventDispatcher.call(event);
            if (event.isCancelled()) {
                stays = true;
                return;
            }
            returning = true;
            Fx.play(services(), Fx.TRIDENT_RETURN, FxContext.of(this));
            if (getEntityMeta() instanceof AbstractArrowMeta meta) meta.setNoClip(true);
        }
        Vec gap = eye.sub(getPosition()).asVec();
        refreshPosition(getPosition().add(0, gap.y() * h.lift(), 0), false, false);
        Vec pull = gap.lengthSquared() > 1e-12 ? gap.normalize().mul(h.pull()) : Vec.ZERO;
        setVelocity(velocityBt.mul(h.keep()).add(pull).mul(TPS)); // also lifts a stuck one out of its block
    }

    private static boolean ownerCanTakeIt(Entity owner) {
        if (owner.isRemoved()) return false;
        if (owner instanceof LivingEntity le && le.isDead()) return false;
        return !(owner instanceof Player p) || p.getGameMode() != GameMode.SPECTATOR;
    }
}
