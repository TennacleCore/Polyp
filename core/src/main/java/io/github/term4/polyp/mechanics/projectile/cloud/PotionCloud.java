package io.github.term4.polyp.mechanics.projectile.cloud;

import io.github.term4.polyp.Polyp;
import io.github.term4.polyp.Services;
import io.github.term4.polyp.api.event.projectile.CloudEffectEvent;
import io.github.term4.polyp.entity.PolypEntity;
import io.github.term4.polyp.mechanics.attribute.catalog.VanillaPotions;
import io.github.term4.polyp.mechanics.damage.types.magic.HealOrHarm;
import io.github.term4.polyp.world.MechanicsWorld;
import io.github.term4.polyp.world.WorldPolicy;
import net.minestom.server.coordinate.Pos;
import net.minestom.server.entity.Entity;
import net.minestom.server.entity.EntityType;
import net.minestom.server.entity.GameMode;
import net.minestom.server.entity.LivingEntity;
import net.minestom.server.entity.Player;
import net.minestom.server.entity.metadata.other.AreaEffectCloudMeta;
import net.minestom.server.event.EventDispatcher;
import net.minestom.server.particle.Particle;
import net.minestom.server.potion.CustomPotionEffect;
import net.minestom.server.potion.Potion;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** {@code AreaEffectCloud}: after its wait, every {@code applyEvery} ticks each body inside takes the effects once per reapply delay. */
public class PotionCloud extends PolypEntity.Base {

    private static final float MAX_RADIUS = 32.0f;

    private final CloudConfig config;
    private final List<CustomPotionEffect> effects;
    private final @Nullable Entity owner;
    private final Map<Entity, Integer> victims = new HashMap<>();
    private float radius;
    private int duration;
    private int age;

    /** {@code effects} with their durations already scaled. */
    public PotionCloud(CloudConfig config, List<CustomPotionEffect> effects, @Nullable Entity owner, Particle particle) {
        super(EntityType.AREA_EFFECT_CLOUD);
        this.config = config;
        this.effects = List.copyOf(effects);
        this.owner = owner;
        this.duration = config.duration();
        setNoGravity(true);
        hasPhysics = false;
        setRadius(config.radius());
        setParticle(config.behavior().particle(this, particle));
    }

    public float radius() { return radius; }

    public void setRadius(float radius) {
        this.radius = Math.clamp(radius, 0.0f, MAX_RADIUS);
        ((AreaEffectCloudMeta) getEntityMeta()).setRadius(this.radius);
    }

    public void setParticle(Particle particle) { ((AreaEffectCloudMeta) getEntityMeta()).setParticle(particle); }

    public int age() { return age; }

    public List<CustomPotionEffect> effects() { return effects; }

    public @Nullable Entity owner() { return owner; }

    @Override
    public void update(long time) {
        age++;
        if (duration != -1 && age - config.waitTime() >= duration) {
            remove();
            return;
        }
        boolean waiting = age < config.waitTime();
        AreaEffectCloudMeta meta = (AreaEffectCloudMeta) getEntityMeta();
        if (meta.isWaiting() != waiting) meta.setWaiting(waiting);
        if (waiting) return;
        if (config.radiusPerTick() != 0 && !shrink(config.radiusPerTick())) return;
        config.behavior().onTick(this);
        if (isRemoved() || age % config.applyEvery() != 0) return;
        victims.values().removeIf(until -> age >= until);
        if (effects.isEmpty()) {
            victims.clear();
            return;
        }
        for (Entity e : MechanicsWorld.of(this).nearbyEntities(getPosition(), radius + 2)) {
            if (!(e instanceof LivingEntity target) || victims.containsKey(target) || !affected(target)) continue;
            CloudEffectEvent event = new CloudEffectEvent(this, target,
                    new ArrayList<>(config.behavior().effects(this, target, effects)));
            EventDispatcher.call(event);
            if (event.isCancelled()) continue;
            victims.put(target, age + config.reapplyDelay());
            apply(target, event.effects());
            if (config.radiusOnUse() != 0 && !shrink(config.radiusOnUse())) return;
            if (config.durationOnUse() != 0 && duration != -1) {
                duration += config.durationOnUse();
                if (duration <= 0) {
                    remove();
                    return;
                }
            }
        }
    }

    // the 0.5-tall box over the disc, then the disc itself
    private boolean affected(LivingEntity target) {
        if (target.isDead() || target instanceof Player p && p.getGameMode() == GameMode.SPECTATOR) return false;
        if (!WorldPolicy.canAffect(this, target) || !config.behavior().affects(this, target)) return false;
        Pos at = getPosition(), tp = target.getPosition();
        var bb = target.getBoundingBox();
        if (tp.y() + bb.relativeEnd().y() < at.y() || tp.y() + bb.relativeStart().y() > at.y() + 0.5) return false;
        double dx = tp.x() - at.x(), dz = tp.z() - at.z();
        return dx * dx + dz * dz <= (double) radius * radius;
    }

    private void apply(LivingEntity target, List<CustomPotionEffect> taken) {
        Services services = Polyp.getInstance().isInitialized() ? Polyp.getInstance().services() : null;
        for (CustomPotionEffect e : taken) {
            if (HealOrHarm.apply(services, target, owner, getPosition(), e, config.instantStrength())) continue;
            VanillaPotions.addEffect(target, new Potion(e.id(), e.amplifier(), e.duration(), VanillaPotions.flags(e)));
        }
        config.behavior().onApply(this, target);
    }

    private boolean shrink(float by) {
        float next = radius + by;
        if (next < config.minRadius()) {
            remove();
            return false;
        }
        setRadius(next);
        return true;
    }

    /** {@code PotionContents.forEachEffect(scale)}: floored, never under a tick; infinite and zero left alone. */
    public static List<CustomPotionEffect> scaled(List<CustomPotionEffect> effects, float scale) {
        List<CustomPotionEffect> out = new ArrayList<>(effects.size());
        for (CustomPotionEffect e : effects) {
            int d = e.duration() == Potion.INFINITE_DURATION || e.duration() == 0 ? e.duration()
                    : Math.max(1, (int) Math.floor(e.duration() * (double) scale));
            out.add(new CustomPotionEffect(e.id(), e.amplifier(), d, e.isAmbient(), e.showParticles(), e.showIcon()));
        }
        return out;
    }

    @Override
    protected void movementTick() {}
}
