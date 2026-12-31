package io.github.term4.polyp.mechanics.projectile.entities;

import io.github.term4.polyp.api.event.projectile.SplashEffectEvent;
import io.github.term4.polyp.Polyp;
import io.github.term4.polyp.world.MechanicsWorld;
import io.github.term4.polyp.world.WorldPolicy;
import io.github.term4.polyp.config.FieldValue;
import io.github.term4.polyp.mechanics.attribute.catalog.PotionColors;
import io.github.term4.polyp.mechanics.attribute.catalog.VanillaPotions;
import io.github.term4.polyp.mechanics.damage.types.magic.HealOrHarm;
import io.github.term4.polyp.mechanics.projectile.ProjectileConfigResolver;
import io.github.term4.polyp.mechanics.projectile.ProjectileSnapshot;
import io.github.term4.polyp.mechanics.projectile.types.ProjectileTypeConfig;
import net.minestom.server.component.DataComponents;
import net.minestom.server.coordinate.Point;
import net.minestom.server.coordinate.Pos;
import net.minestom.server.entity.Entity;
import net.minestom.server.entity.EntityType;
import net.minestom.server.entity.LivingEntity;
import net.minestom.server.entity.Player;
import net.minestom.server.entity.metadata.item.LingeringPotionMeta;
import net.minestom.server.entity.metadata.item.SplashPotionMeta;
import net.minestom.server.instance.Instance;
import net.minestom.server.event.EventDispatcher;
import net.minestom.server.item.ItemStack;
import net.minestom.server.item.Material;
import net.minestom.server.item.component.PotionContents;
import net.minestom.server.network.packet.server.play.WorldEventPacket;
import net.minestom.server.potion.CustomPotionEffect;
import net.minestom.server.potion.Potion;
import net.minestom.server.potion.PotionEffect;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * Splash potion projectile: applies the item's effect payload within its {@link ProjectileTypeConfig.Splash} reach.
 * Two models via {@code modernSplash}: 1.8 (default) measures from the body's feet, the directly-hit entity at 1.0;
 * 26.1 measures box-to-box (no direct-hit case). Instant effects route through {@link HealOrHarm}; the glass break is
 * per-viewer level event 2002/2007 ({@link #broadcastSplashEvent}).
 */
public class SplashPotionEntity extends ManagedProjectile {

    static final int SPLASH_LEVEL_EVENT = 2002;
    private static final int SPLASH_LEVEL_EVENT_INSTANT = 2007;

    /** Whether MODERN viewers get the 1.8 particle palette ({@code legacyPotionColors}). */
    private final boolean legacyPalette;
    /** 26.1 impact semantics ({@code modernSplash}). */
    private final boolean modernModel;
    private final ProjectileTypeConfig.Splash reach;

    public SplashPotionEntity(@Nullable Entity shooter, @NotNull EntityType entityType,
                              ProjectileSnapshot snap, ProjectileTypeConfig effectiveConfig) {
        super(shooter, entityType, snap, effectiveConfig);
        // a modern client renders the whole entity from this item, so an empty one spawns an invisible potion
        ItemStack item = snap.item();
        setPotion(item != null && !item.isAir() ? item : ItemStack.of(defaultItem()));
        var ctx = ProjectileConfigResolver.ProjectileContext.of(snap, services());
        this.legacyPalette = FieldValue.resolve(effectiveConfig.legacyPotionColors, ctx, Boolean.FALSE);
        this.modernModel = FieldValue.resolve(effectiveConfig.modernSplash, ctx, Boolean.FALSE);
        this.reach = FieldValue.resolve(effectiveConfig.splash, ctx, ProjectileTypeConfig.Splash.VANILLA);
    }

    @Override
    protected void onImpact(@Nullable Entity hitEntity) {
        Instance instance = getInstance();
        ItemStack item = potion();
        if (instance == null) return;
        List<CustomPotionEffect> payload = VanillaPotions.payload(item,
                modernModel ? VanillaPotions.Contents.MODERN : VanillaPotions.Contents.LEGACY);
        Point at = getPosition();
        Float scale = item.get(DataComponents.POTION_DURATION_SCALE);
        release(item, payload, at, hitEntity, scale != null ? scale : 1.0f);
        broadcastSplashEvent(item, payload, at);
    }

    protected Material defaultItem() { return Material.SPLASH_POTION; }

    private void setPotion(ItemStack item) {
        if (getEntityMeta() instanceof SplashPotionMeta m) m.setItem(item);
        else if (getEntityMeta() instanceof LingeringPotionMeta m) m.setItem(item);
    }

    private ItemStack potion() {
        if (getEntityMeta() instanceof SplashPotionMeta m) return m.getItem();
        if (getEntityMeta() instanceof LingeringPotionMeta m) return m.getItem();
        return ItemStack.of(defaultItem());
    }

    protected void release(ItemStack item, List<CustomPotionEffect> payload, Point at, @Nullable Entity hitEntity, float durationScale) {
        if (payload.isEmpty()) return;
        if (modernModel) splashModern(at, payload, durationScale);
        else splash(at, hitEntity, payload, durationScale);
    }

    /**
     * The glass break + particle cloud (level event 2002), split per viewer: a legacy client reads the event data as a
     * raw 1.8 potion VALUE (Via passes it through untranslated - RGB would be garbage to it), a modern client as an RGB
     * color ({@code legacyPotionColors} picks the palette).
     *
     * <p>TODO: relocate to the vanilla featureset when it lands, with the other absent vanilla broadcasts.
     */
    private void broadcastSplashEvent(ItemStack item, List<CustomPotionEffect> payload, Point at) {
        PotionContents contents = item.get(DataComponents.POTION_CONTENTS);
        int color = legacyPalette ? PotionColors.legacyColor(contents, payload) : PotionColors.color(contents, payload);
        int legacyValue = VanillaPotions.legacySplashValue(contents != null ? contents.potion() : null);
        int event = modernModel && hasInstantPotion(contents) ? SPLASH_LEVEL_EVENT_INSTANT : SPLASH_LEVEL_EVENT;
        breakGlass(this, at, event, color, legacyValue);
    }

    static void breakGlass(Entity bottle, Point at, int event, int color, int legacyValue) {
        var polyp = Polyp.getInstance();
        var clientInfo = polyp.isInitialized() ? polyp.clientInfo() : null;
        for (Player viewer : bottle.getViewers()) {
            boolean legacy = clientInfo != null && clientInfo.isLegacy(viewer);
            viewer.sendPacket(legacy ? new WorldEventPacket(SPLASH_LEVEL_EVENT, at, legacyValue, false)
                    : new WorldEventPacket(event, at, color, false));
        }
    }

    /** 26.1 {@code Potion.hasInstantEffects} on the registry potion - custom effects don't flip the event. */
    private static boolean hasInstantPotion(@Nullable PotionContents contents) {
        if (contents == null || contents.potion() == null) return false;
        for (CustomPotionEffect e : VanillaPotions.effects(contents.potion())) {
            if (e.id() == PotionEffect.INSTANT_HEALTH || e.id() == PotionEffect.INSTANT_DAMAGE) return true;
        }
        return false;
    }

    private void splash(Point at, @Nullable Entity hitEntity,
                        List<CustomPotionEffect> payload, float durationScale) {
        for (Entity entity : MechanicsWorld.of(this).nearbyEntities(at, gatherRadius())) {
            if (!(entity instanceof LivingEntity living) || !WorldPolicy.canAffect(this, living)) continue;
            // vanilla gathers from the impact box grown (4, 2, 4); the y gate is what the box adds over the distance one
            if (Math.abs(living.getPosition().y() - at.y()) > reach.reachY() + living.getBoundingBox().height()) continue;
            double distSq = living.getPosition().distanceSquared(at);
            if (distSq >= reach.radius() * reach.radius() && living != hitEntity) continue;
            double intensity = living == hitEntity ? 1.0 : reach.falloff().applyAsDouble(Math.sqrt(distSq) / reach.radius());
            applyPayload(living, at, payload, intensity, durationScale);
        }
    }

    /** 26.1: the potion's REAL box at the impact point (the physics box is a point) vs the target grown by the ramped
     *  hit margin ({@code ProjectileUtil.computeMargin}). */
    private void splashModern(Point at, List<CustomPotionEffect> payload, float durationScale) {
        double halfWidth = getEntityType().width() / 2.0, height = getEntityType().height();
        double margin = Math.max(0.0, Math.min(0.3, (getAliveTicks() - 2) / 20.0));
        for (Entity entity : MechanicsWorld.of(this).nearbyEntities(at, gatherRadius())) {
            if (!(entity instanceof LivingEntity living) || living.isDead()
                    || !WorldPolicy.canAffect(this, living)) continue; // isAffectedByPotions
            Pos ep = living.getPosition();
            var bb = living.getBoundingBox();
            double ey0 = ep.y() + bb.relativeStart().y(), ey1 = ep.y() + bb.relativeEnd().y();
            // candidates come from the potion box grown (4, 2, 4), un-margined; y is the only axis it gates beyond the distance check
            if (ey0 > at.y() + height + reach.reachY() || ey1 < at.y() - reach.reachY()) continue;
            double gx = axisGap(ep.x() + bb.relativeStart().x() - margin, ep.x() + bb.relativeEnd().x() + margin,
                    at.x() - halfWidth, at.x() + halfWidth);
            double gy = axisGap(ey0 - margin, ey1 + margin, at.y(), at.y() + height);
            double gz = axisGap(ep.z() + bb.relativeStart().z() - margin, ep.z() + bb.relativeEnd().z() + margin,
                    at.z() - halfWidth, at.z() + halfWidth);
            double distSq = gx * gx + gy * gy + gz * gz;
            if (distSq >= reach.radius() * reach.radius()) continue;
            applyPayload(living, at, payload, reach.falloff().applyAsDouble(Math.sqrt(distSq) / reach.radius()), durationScale);
        }
    }

    private double gatherRadius() {
        return Math.max(8.0, reach.radius() + reach.reachY() + 2.0);
    }

    /** Interval separation, {@code 0} when overlapping - one axis of the 26.1 AABB distance. */
    private static double axisGap(double minA, double maxA, double minB, double maxB) {
        return Math.max(0.0, Math.max(minB - maxA, minA - maxB));
    }

    private void applyPayload(LivingEntity living, Point at, List<CustomPotionEffect> payload,
                              double intensity, float durationScale) {
        SplashEffectEvent event = new SplashEffectEvent(this, living, new ArrayList<>(payload), intensity);
        EventDispatcher.call(event);
        if (event.isCancelled()) return;
        intensity = event.intensity();
        for (CustomPotionEffect e : event.effects()) {
            if (HealOrHarm.apply(services(), living, getShooter(), at, e, intensity)) continue;
            int duration = (int) (intensity * e.duration() * durationScale + 0.5);
            if (duration > reach.minTicks()) {
                VanillaPotions.addEffect(living, new Potion(e.id(), e.amplifier(), duration, VanillaPotions.flags(e)));
            }
        }
    }
}
