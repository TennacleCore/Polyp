package io.github.term4.polyp.mechanics.projectile.entities.arrow;

import io.github.term4.polyp.world.MechanicsWorld;
import io.github.term4.polyp.world.WorldPolicy;
import io.github.term4.polyp.fx.FxContext;
import io.github.term4.polyp.fx.Fx;
import io.github.term4.polyp.mechanics.projectile.ProjectileConfigResolver.ResolvedHit;
import io.github.term4.polyp.mechanics.attribute.catalog.VanillaPotions;
import io.github.term4.polyp.config.FieldValue;
import io.github.term4.polyp.mechanics.projectile.ProjectileConfigResolver;
import io.github.term4.polyp.mechanics.projectile.ProjectileSnapshot;
import io.github.term4.polyp.mechanics.projectile.ProjectileSystem;
import io.github.term4.polyp.mechanics.projectile.entities.ManagedProjectile;
import io.github.term4.polyp.mechanics.projectile.entities.ProjectileEntity;
import io.github.term4.polyp.mechanics.projectile.types.ProjectileTypeConfig;
import io.github.term4.polyp.util.tick.TickScaler;
import net.kyori.adventure.key.Key;
import net.minestom.server.collision.BoundingBox;
import net.minestom.server.coordinate.Pos;
import net.minestom.server.entity.Entity;
import net.minestom.server.entity.EntityType;
import net.minestom.server.entity.GameMode;
import net.minestom.server.entity.LivingEntity;
import net.minestom.server.entity.Player;
import net.minestom.server.entity.metadata.projectile.AbstractArrowMeta;
import net.minestom.server.item.ItemStack;
import net.minestom.server.item.Material;
import net.minestom.server.network.packet.server.play.CollectItemPacket;
import net.minestom.server.network.packet.server.play.ParticlePacket;
import net.minestom.server.particle.Particle;
import net.minestom.server.potion.CustomPotionEffect;
import net.minestom.server.potion.Potion;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Arrow projectile: vanilla velocity-based damage ({@code ceil(speed * damage) (+ crit bonus)}), sticks in blocks
 * (frozen + periodic re-sync from {@link ProjectileEntity}) instead of breaking, and can be picked up while stuck.
 * {@link #setCritical} (set by the bow at full draw) adds the crit bonus + particles. Config: {@code Vanilla18.arrow()}.
 * Power adds {@code 0.5×level + 0.5} to the per-velocity damage and Punch the extra hit knockback (both captured at
 * launch; see {@link ProjectileEntity#punchLevel()}). TODO: a dedicated {@code minecraft:arrow} damage type.
 */
public class ArrowEntity extends ManagedProjectile {

    /** Vanilla {@code 7}. */
    private int shakeTicks = 7;

    // Pickup geometry (ProjectileTypeConfig.pickupBox, stamped at launch; default vanilla). Collected when the arrow's
    // boxWidth x boxHeight box intersects a player's bbox inflated (inflateH, inflateV, inflateH).
    private double pickupInflateH = ProjectileTypeConfig.PickupBox.VANILLA.inflateH();
    private double pickupInflateV = ProjectileTypeConfig.PickupBox.VANILLA.inflateV();
    private double pickupBoxHalfWidth = ProjectileTypeConfig.PickupBox.VANILLA.boxWidth() / 2;
    private double pickupBoxHeight = ProjectileTypeConfig.PickupBox.VANILLA.boxHeight();
    /** Broad-phase player scan radius derived from the geometry - a spatial pre-filter only; {@link #withinPickupBox} is the exact test. */
    private double pickupScanRange = computeScanRange(ProjectileTypeConfig.PickupBox.VANILLA);

    private boolean critical;
    /** Who may collect this arrow once stuck (vanilla {@code EntityArrow.fromPlayer}); the bow sets it per gamemode. */
    private Pickup pickup = Pickup.ALLOWED;
    /** Remaining pickup-cooldown ticks after sticking (vanilla shake). */
    private int shake;

    /** Tipped-arrow payload captured at launch off the item's {@code potion_contents}: effects applied to a struck entity. Empty = plain arrow. */
    private List<CustomPotionEffect> onHitEffects = List.of();
    /** The item's {@code potion_duration_scale} (vanilla bakes {@code 0.125} = 1/8 onto a crafted tipped arrow); default {@code 1.0}. */
    private float potionDurationScale = 1.0f;
    private ItemStack pickupItem = ItemStack.of(Material.ARROW);
    /** Bodies past the first it may go through; 0 = none. Cleared when it sticks. */
    private int pierceLevel;
    private final Set<Integer> pierced = new HashSet<>();

    /** Whether a kept shot (Infinity, creative) still lands a collectable arrow. */
    public boolean infinityPickup() { return infinityPickup; }

    /** Who may pick up a stuck arrow (vanilla {@code AbstractArrow.Pickup}): none, any player (survival gets the item), or creative only. */
    public enum Pickup { DISALLOWED, ALLOWED, CREATIVE_ONLY }

    /** {@code critParticles} resolved at launch: the flag is a spawn-time visual, not a per-hit value. */
    private final @Nullable Boolean critParticles;
    private final boolean infinityPickup;

    public ArrowEntity(@Nullable Entity shooter, @NotNull EntityType entityType,
                       ProjectileSnapshot snap, ProjectileTypeConfig effectiveConfig) {
        super(shooter, entityType, snap, effectiveConfig);
        ProjectileConfigResolver.ProjectileContext ctx = ProjectileConfigResolver.ProjectileContext.of(snap, services());
        this.critParticles = FieldValue.resolve(effectiveConfig.critParticles, ctx);
        this.infinityPickup = FieldValue.resolve(effectiveConfig.infinityPickup, ctx, Boolean.FALSE);
    }

    /**
     * Marks the arrow critical (full draw). The particle flag and the damage roll are separate knobs, so a
     * server can show the trail without the bonus (scrims) or vice versa; unset, both follow the draw.
     */
    public void setCritical(boolean critical) {
        this.critical = critical;
        boolean flag = critParticles != null ? critParticles : critical;
        if (getEntityMeta() instanceof AbstractArrowMeta meta) meta.setCritical(flag);
    }

    /** The optional {@code deflectParticles} cosmetic trail ({@link #deflectVisible}). */
    private void spawnDeflectTrail() {
        Pos p = getPosition();
        sendPacketToViewersAndSelf(new ParticlePacket(Particle.CRIT, p.x(), p.y(), p.z(), 0.05f, 0.05f, 0.05f, 0f, 2));
    }

    public void setPickup(Pickup pickup) { this.pickup = pickup; }

    /** What a collector gets: vanilla hands back the fired stack, one of it. */
    public void setPickupItem(ItemStack item) { this.pickupItem = item.withAmount(1); }

    public void setPierceLevel(int level) {
        this.pierceLevel = Math.max(0, level);
        if (getEntityMeta() instanceof AbstractArrowMeta meta) meta.setPiercingLevel((byte) Math.min(127, pierceLevel));
    }

    public int pierceLevel() { return pierceLevel; }

    @Override
    protected boolean piercing() { return pierceLevel > 0; }

    @Override
    protected boolean canHit(@NotNull Entity entity) {
        return !pierced.contains(entity.getEntityId()) && super.canHit(entity);
    }

    // AbstractArrow.onHitEntity: past level + 1 bodies the arrow is gone, hitting nothing
    @Override
    protected boolean onHit(@NotNull Entity target) {
        if (pierceLevel > 0) {
            if (pierced.size() >= pierceLevel + 1) return true;
            pierced.add(target.getEntityId());
        }
        return super.onHit(target);
    }

    public void setPickupBox(ProjectileTypeConfig.PickupBox box) {
        this.pickupInflateH = box.inflateH();
        this.pickupInflateV = box.inflateV();
        this.pickupBoxHalfWidth = box.boxWidth() / 2;
        this.pickupBoxHeight = box.boxHeight();
        this.pickupScanRange = computeScanRange(box);
    }

    /** Max arrow-to-player distance where the pickup boxes can overlap (+margin), from the geometry + a conservative player box. Bounds the pre-filter only. */
    private static double computeScanRange(ProjectileTypeConfig.PickupBox box) {
        double maxH = box.inflateH() + 0.3 + box.boxWidth() / 2;
        double maxV = Math.max(box.inflateV() + box.boxHeight(), 2.0 + box.inflateV());
        return Math.sqrt(maxH * maxH + maxV * maxV + maxH * maxH) + 0.25;
    }

    @Override
    protected float hitDamage(ResolvedHit hit, @NotNull Entity target) {
        // vanilla: ceil(speed * (damage + Power bonus)), +rand(i/2+2) on crit
        double damage = hit.damage();
        if (hit.powerBonus() != null) damage += hit.powerBonus();
        else if (powerLevel() > 0) damage += powerLevel() * 0.5 + 0.5;
        // vanilla reads the CLIENT-rate velocity: a coarse scope stores the server step, which is scaled
        double speed = subStepping() ? velocityBt.length()
                : velocityBt.length() / Math.max(1.0e-6, TickScaler.stepsPerTick(scopeSubject()));
        int dmg = (int) Math.ceil(speed * damage);
        if (dmg < 0) dmg = 0;
        Boolean roll = hit.critDamage();
        if (roll != null ? roll : critical) dmg += ThreadLocalRandom.current().nextInt(dmg / 2 + 2);
        return dmg;
    }

    public void setShakeTicks(int ticks) { this.shakeTicks = ticks; }

    protected Key hitSound() { return Fx.ARROW_HIT; }

    private Key groundSound = Fx.ARROW_HIT;

    /** A crossbow's arrows land with its own sound. */
    public void setGroundSound(Key fx) { this.groundSound = fx; }

    protected Key groundSound() { return groundSound; }

    @Override
    protected void onImpact(@Nullable Entity hitEntity) {
        if (hitEntity != null) Fx.play(services(), hitSound(), FxContext.of(this)); // block hits go through onStuck
        if (!(hitEntity instanceof LivingEntity le)) return;
        // hit-marker "ding" to the shooter, on a real target - not a self-hit
        if (shooter instanceof Player && shooter != le) Fx.play(services(), Fx.ARROW_HIT_PLAYER, FxContext.of(shooter, le));
        if (resolveHit(le).stuckInBody() && pierceLevel <= 0) StuckArrows.add(le, 1);
        applyOnHitEffects(le);
    }

    // vanilla bounces here: no bowhit, no ding, nothing stuck, no effects
    @Override
    protected void onRefusedImpact(@Nullable Entity hitEntity) {}

    public void setOnHitEffects(List<CustomPotionEffect> effects, float durationScale) {
        this.onHitEffects = effects;
        this.potionDurationScale = durationScale;
    }

    /** Vanilla {@code Arrow.doPostHurtEffects}, routed through the attribute potion lifecycle (TPS scaling, source behavior). */
    private void applyOnHitEffects(LivingEntity le) {
        for (CustomPotionEffect e : onHitEffects) {
            VanillaPotions.addEffect(le, new Potion(e.id(), e.amplifier(), scaledDuration(e.duration()), VanillaPotions.flags(e)));
        }
    }

    /** {@code MobEffectInstance.withScaledDuration}: floors to a one-tick minimum, and leaves infinite and zero alone. */
    private int scaledDuration(int duration) {
        if (duration == Potion.INFINITE_DURATION || duration == 0) return duration;
        return Math.max(1, (int) Math.floor(duration * (double) potionDurationScale));
    }

    @Override
    protected boolean onStuck() {
        pierceLevel = 0;
        pierced.clear();
        shake = TickScaler.duration(this, shakeTicks, ProjectileSystem.KEY); // decrements per server tick, so scale it
        if (getEntityMeta() instanceof AbstractArrowMeta meta) meta.setInGround(true);
        Fx.play(services(), groundSound(), FxContext.of(this));
        return super.onStuck();
    }

    @Override
    protected void onUnstuck() {
        if (getEntityMeta() instanceof AbstractArrowMeta meta) meta.setInGround(false);
        super.onUnstuck();
    }

    @Override
    protected void updateProjectile(long time) {
        super.updateProjectile(time);
        if (deflectVisible && !isStuck()) spawnDeflectTrail();
        if (!collectable()) return;
        if (shake > 0) { shake--; return; } // vanilla pickup delay: no collecting while the arrow is still shaking
        if (pickup == Pickup.DISALLOWED) return;
        var instance = getInstance();
        if (instance == null) return;
        Pos arrow = getPosition();
        Player[] collected = {null};
        MechanicsWorld.of(this).forEachMemberWithin(arrow, pickupScanRange, p -> {
            if (collected[0] == null && WorldPolicy.canAffect(p, this) && canCollect(p) && mayCollect(p) && withinPickupBox(arrow, p)) collected[0] = p;
        });
        Player p = collected[0];
        if (p == null) return;
        // vanilla EntityArrow.d gates on inventory.pickup succeeding; creative takes no item. TODO: offhand
        if (pickup == Pickup.ALLOWED && p.getGameMode() != GameMode.CREATIVE
                && !p.getInventory().addItemStack(pickupItem)) return; // inventory full -> arrow stays stuck
        // the arrow flies into the collector before remove() sends the destroy
        Fx.play(services(), Fx.ITEM_PICKUP, FxContext.of(this));
        sendPacketToViewersAndSelf(new CollectItemPacket(getEntityId(), p.getEntityId(), 1));
        remove();
    }

    protected boolean collectable() { return isStuck(); }

    protected boolean mayCollect(Player p) { return true; }

    public Pickup pickup() { return pickup; }

    protected ItemStack pickupItem() { return pickupItem; }

    /** Whether {@code p} may collect this arrow given its {@link Pickup} mode (vanilla {@code EntityArrow.d} gate). */
    private boolean canCollect(Player p) {
        // dead players collide with nothing (1.8 EntityPlayer.onUpdate gates the sweep on health > 0)
        if (p.isDead() || p.getGameMode() == GameMode.SPECTATOR) return false;
        return switch (pickup) {
            case DISALLOWED -> false;
            case ALLOWED -> true;
            case CREATIVE_ONLY -> p.getGameMode() == GameMode.CREATIVE;
        };
    }

    /** AABB overlap: the arrow's {@code boxWidth x boxHeight} box vs {@code player}'s bbox inflated by {@code (inflateH, inflateV, inflateH)}. */
    private boolean withinPickupBox(Pos arrow, Player p) {
        BoundingBox bb = p.getBoundingBox();
        Pos pp = p.getPosition();
        return arrow.x() + pickupBoxHalfWidth >= pp.x() + bb.relativeStart().x() - pickupInflateH
                && arrow.x() - pickupBoxHalfWidth <= pp.x() + bb.relativeEnd().x() + pickupInflateH
                && arrow.y() + pickupBoxHeight >= pp.y() + bb.relativeStart().y() - pickupInflateV
                && arrow.y() <= pp.y() + bb.relativeEnd().y() + pickupInflateV
                && arrow.z() + pickupBoxHalfWidth >= pp.z() + bb.relativeStart().z() - pickupInflateH
                && arrow.z() - pickupBoxHalfWidth <= pp.z() + bb.relativeEnd().z() + pickupInflateH;
    }
}
