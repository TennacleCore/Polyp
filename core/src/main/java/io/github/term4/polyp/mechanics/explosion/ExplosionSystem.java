package io.github.term4.polyp.mechanics.explosion;

import io.github.term4.polyp.util.HeldItems;
import io.github.term4.polyp.MechanicsKeys;
import io.github.term4.polyp.MechanicsModule;
import io.github.term4.polyp.Polyp;
import io.github.term4.polyp.Services;
import io.github.term4.polyp.api.event.explosion.ExplosionEvent;
import io.github.term4.polyp.fx.Fx;
import io.github.term4.polyp.fx.FxContext;
import io.github.term4.polyp.mechanics.attribute.defense.Bypass;
import io.github.term4.polyp.mechanics.damage.DamageSnapshot;
import io.github.term4.polyp.mechanics.damage.DamageSystem;
import io.github.term4.polyp.mechanics.damage.Hurtable;
import io.github.term4.polyp.mechanics.damage.types.fall.FallDamage;
import io.github.term4.polyp.mechanics.itemdamage.ItemDamageSystem;
import io.github.term4.polyp.mechanics.damage.types.explosion.ExplosionDamage;
import io.github.term4.polyp.mechanics.explosion.ExplosionConfigResolver.ExplosionContext;
import io.github.term4.polyp.mechanics.explosion.ExplosionConfigResolver.ResolvedExplosionConfig;
import io.github.term4.polyp.mechanics.knockback.KnockbackConfig;
import io.github.term4.polyp.mechanics.knockback.KnockbackSnapshot;
import io.github.term4.polyp.mechanics.knockback.KnockbackSystem;
import io.github.term4.polyp.presets.vanilla18.Knockback;
import io.github.term4.polyp.world.MechanicsWorld;
import io.github.term4.polyp.world.WorldPolicy;
import io.github.term4.polyp.tracking.motion.VelocityContext;
import io.github.term4.polyp.tracking.motion.VelocityRule;
import io.github.term4.polyp.util.Directions;
import net.kyori.adventure.key.Key;
import net.minestom.server.coordinate.Point;
import net.minestom.server.coordinate.Vec;
import net.minestom.server.entity.Entity;
import net.minestom.server.entity.ItemEntity;
import net.minestom.server.entity.LivingEntity;
import net.minestom.server.entity.Player;
import net.minestom.server.event.Event;
import net.minestom.server.event.EventDispatcher;
import io.github.term4.polyp.api.event.explosion.TntPrimeEvent;
import io.github.term4.polyp.entity.PrimedTnt;
import io.github.term4.polyp.mechanics.projectile.entities.ProjectileEntity;
import io.github.term4.polyp.platform.player.HitHold;
import io.github.term4.polyp.platform.player.PacketDelay;
import io.github.term4.polyp.platform.player.PolypPlayer;
import net.minestom.server.event.player.PlayerBlockPlaceEvent;
import net.minestom.server.item.ItemStack;
import net.minestom.server.event.EventNode;
import net.minestom.server.instance.block.Block;
import net.minestom.server.instance.Explosion;
import net.minestom.server.instance.ExplosionSupplier;
import net.minestom.server.instance.Instance;
import net.minestom.server.network.packet.server.play.EntityImpulsePacket;
import net.minestom.server.network.packet.server.play.ExplosionPacket;
import net.minestom.server.particle.Particle;
import net.minestom.server.property.ServerProperties;
import net.minestom.server.sound.SoundEvent;
import net.minestom.server.utils.WeightedList;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;
import java.util.function.Consumer;

/**
 * Explosion system: entity selection + exposure raytrace + the vanilla falloff curve, fired through {@link ExplosionEvent}.
 * Knockback rides the {@link KnockbackSystem}, damage the {@link DamageSystem}; block breaking is a listener's job
 * (off {@link ExplosionEvent#center()} + power).
 */
public final class ExplosionSystem implements MechanicsModule {

    public static final Key KEY = Key.key("polyp:explosion");

    /** Radius used when neither the call nor the config supplies one (vanilla TNT). */
    public static final float DEFAULT_POWER = 4.0f;

    private final @Nullable ExplosionConfig config;
    private final Services services;
    private final EventNode<@NotNull Event> node;

    public ExplosionSystem(Polyp polyp, @Nullable ExplosionConfig config) {
        this.config = config;
        this.services = polyp.services();
        this.node = EventNode.all("polyp:explosion");
        // the Hypixel-BedWars/MineMen server behavior, per scope; the block never exists
        node.addListener(PlayerBlockPlaceEvent.class, e -> {
            if (!e.getBlock().compare(Block.TNT)) return;
            Player p = e.getPlayer();
            MechanicsWorld world = MechanicsWorld.of(p);
            PrimedTnt.Config tnt = resolveTnt(p, world, TntPrimeEvent.Cause.PLACEMENT, p.getItemInHand(e.getHand()));
            if (!tnt.igniteOnPlace()) return;
            PrimedTnt primed = PrimedTnt.spawn(this, world, e.getBlockPosition(), tnt, p,
                    TntPrimeEvent.Cause.PLACEMENT);
            if (primed == null) return; // a refused prime leaves the block placed, as vanilla
            e.setCancelled(true);
            HeldItems.useSwing(p, e.getHand());
            HeldItems.consumeOne(p, e.getHand());
        });
    }

    /** The scope-resolved TNT knobs for one prime: {@code igniter}'s chain when present, else the world's. */
    public PrimedTnt.Config resolveTnt(@Nullable Entity igniter, MechanicsWorld world, TntPrimeEvent.Cause cause) {
        return resolveTnt(igniter, world, cause, null);
    }

    /** {@link #resolveTnt(Entity, MechanicsWorld, TntPrimeEvent.Cause)} for {@code item}, whose stamped kind may carry its own knobs. */
    public PrimedTnt.Config resolveTnt(@Nullable Entity igniter, MechanicsWorld world, TntPrimeEvent.Cause cause,
                                       @Nullable ItemStack item) {
        TntConfig cfg = igniter != null ? services.profiles().resolve(igniter, MechanicsKeys.TNT)
                : services.profiles().resolveWorld(world, MechanicsKeys.TNT);
        return TntConfigResolver.resolve(cfg, new TntConfigResolver.TntContext(igniter, world, cause, services, item));
    }

    public @Nullable PrimedTnt primeTnt(Instance instance, Point pos, @Nullable Entity igniter,
                                        TntPrimeEvent.Cause cause) {
        return primeTnt(MechanicsWorld.of(instance), pos, igniter, cause);
    }

    /**
     * Scope-resolved prime at {@code pos}: converts a TNT block sitting there, else a blockless spawn. The default
     * entry point; explicit-config control stays on {@link PrimedTnt#spawn}/{@link PrimedTnt#ignite}.
     */
    public @Nullable PrimedTnt primeTnt(MechanicsWorld world, Point pos, @Nullable Entity igniter,
                                        TntPrimeEvent.Cause cause) {
        PrimedTnt.Config cfg = resolveTnt(igniter, world, cause);
        return world.getBlock(pos).compare(Block.TNT)
                ? PrimedTnt.ignite(this, world, pos, cfg, igniter, cause)
                : PrimedTnt.spawn(this, world, pos, cfg, igniter, cause);
    }

    /** Per-player explosion: every player in the world gets the visual, those in range their own falloff knockback. */
    public void explode(@NotNull Instance instance, @NotNull Point center, float power) {
        explode(instance, center, power, null);
    }

    public void explode(@NotNull Instance instance, @NotNull Point center, float power, @Nullable Entity source) {
        explode(instance, center, power, source, null);
    }

    public void explode(@NotNull Instance instance, @NotNull Point center, float power, @Nullable Entity source, @Nullable Entity directHit) {
        explode(MechanicsWorld.of(instance), center, power, source, directHit);
    }

    /** {@code directHit} = the entity the projectile struck (or {@code null}); only it is subject to the {@link ExplosionConfig#knockbackImpactFloor knockback impact gate}. */
    public void explode(@NotNull MechanicsWorld world, @NotNull Point center, float power, @Nullable Entity source, @Nullable Entity directHit) {
        detonate(world, center, power, source, directHit, resolve(world, center, source, (double) power));
    }

    /** {@code blast} overrides the scope where the exploder decides: a respawn anchor always burns, a wind charge only pushes. */
    public void explode(@NotNull MechanicsWorld world, @NotNull Point center, float power, @Nullable Entity source,
                        @Nullable Entity directHit, @NotNull Blast blast) {
        detonate(world, center, power, source, directHit, resolve(world, center, source, (double) power).with(blast), blast);
    }

    /** Per-player explosion using the configured (or default) radius. */
    public void explode(@NotNull Instance instance, @NotNull Point center, @Nullable Entity source) {
        MechanicsWorld world = MechanicsWorld.of(instance);
        ResolvedExplosionConfig resolved = resolve(world, center, source);
        float power = resolved.power() != null ? resolved.power().floatValue() : DEFAULT_POWER;
        detonate(world, center, power, source, null, resolved);
    }

    private void detonate(MechanicsWorld world, Point center, float power,
                          @Nullable Entity source, @Nullable Entity directHit, ResolvedExplosionConfig resolved) {
        detonate(world, center, power, source, directHit, resolved, Blast.PLAIN);
    }

    private void detonate(MechanicsWorld world, Point center, float power, @Nullable Entity source,
                          @Nullable Entity directHit, ResolvedExplosionConfig resolved, Blast blast) {
        ExplosionEvent event = computeAndFire(world, center, power, source, resolved, blast);
        if (event == null) return;
        applyEffects(world, center, power, source, directHit, event.targets(), resolved, blast);
        for (ExplosionEvent.Target target : event.targets()) {
            if (!(target.entity() instanceof Player player)) continue;
            if (!blast.softensFall()) FallDamage.endImpulseGrace(player);
            else if (target.knockback() != null) FallDamage.softenFall(player);
        }
        // 1.8 gates hugeexplosion on strength >= 2 (Explosion.doExplosionB), but the field is gone from the 1.21.2+
        // packet and ViaBackwards hardcodes 0 downgrading it, so the client can only ever self-pick the small one
        if (power >= 2.0f && blast.particle() == Particle.EXPLOSION) Fx.play(services, Fx.EXPLOSION_EMITTER, FxContext.at(world, center, source));
        // AFTER the damage pass, per vanilla (ServerExplosion.explode: select -> hurtEntities -> interactWithBlocks)
        if (resolved.blockBreaking() != null && !event.blocks().isEmpty()) {
            Runnable clear = () -> {
                List<Point> broken = ExplosionBlocks.destroy(world, event.blocks(), power, resolved.blockBreaking(), source);
                // BROKEN (Hypixel) lights only vacated cells; SELECTED (vanilla) may light any cell the blast reached
                if (resolved.fire()) ExplosionBlocks.placeFire(world, resolved.fireScope().cells(event.blocks(), broken));
            };
            // the push went out above; MineMen clears a tick later, so the ceiling is still there for the tick
            // the client integrates it. Selected against intact geometry either way
            afterTicks(world, resolved.blockBreakDelayTicks(), clear);
        }
    }

    private static void afterTicks(MechanicsWorld world, int ticks, Runnable task) {
        if (ticks <= 0) { task.run(); return; }
        world.scheduleNextTick(w -> afterTicks(w, ticks - 1, task));
    }

    private ExplosionContext context(MechanicsWorld world, Point center, @Nullable Entity source) {
        return ExplosionContext.of(world.instance(), center, source, services);
    }

    /**
     * One grouped explosion (single packet to everyone): cheaper, but the shared {@code knockback} is applied uniformly
     * by every client (pass {@code null} for none). Damage is still per-entity. Use {@link #explode} for falloff knockback.
     */
    public void explodeUniform(@NotNull Instance instance, @NotNull Point center, float power,
                               @Nullable Entity source, @Nullable Vec knockback) {
        MechanicsWorld world = MechanicsWorld.of(instance);
        ResolvedExplosionConfig resolved = resolve(world, center, source, (double) power);
        ExplosionEvent event = computeAndFire(world, center, power, source, resolved);
        if (event == null) return;
        applyDamage(source, center, event.targets(), resolved.damageBypass());
        world.broadcast(packet(center, power, Blast.PLAIN));
        if (knockback != null) for (Player player : world.watchers()) player.sendPacket(impulse(player, knockback));
        if (power >= 2.0f) Fx.play(services, Fx.EXPLOSION_EMITTER, FxContext.at(world, center, source));
    }

    /** Config: the source's scope chain (player -&gt; world -&gt; instance -&gt; global) over the install config. A
     *  SOURCELESS blast still belongs to a world, so it resolves that chain rather than dropping to the install
     *  config - otherwise a world-scoped preset silently reverted to vanilla (one-shotting its own ground loot). */
    private ResolvedExplosionConfig resolve(MechanicsWorld world, Point center, @Nullable Entity source) {
        return resolve(world, center, source, null);
    }

    private ResolvedExplosionConfig resolve(MechanicsWorld world, Point center, @Nullable Entity source,
                                            @Nullable Double power) {
        // a tick-late detonation (Hypixel's fireball) fires from a source already removed, and a removed entity
        // has no instance to walk - the world we were handed still names the shard and the map
        ExplosionConfig scoped = source != null && source.getInstance() != null
                ? services.profiles().resolve(source, MechanicsKeys.EXPLOSION)
                : services.profiles().resolveWorld(world, MechanicsKeys.EXPLOSION);
        return ExplosionConfigResolver.resolve(scoped != null ? scoped : config,
                ExplosionContext.of(world.instance(), center, source, services, power));
    }

    /** Builds the per-entity result set, fires the event, and returns the (possibly listener-edited) targets, or {@code null} if cancelled. */
    private @Nullable ExplosionEvent computeAndFire(MechanicsWorld world, Point center, float power,
                                                    @Nullable Entity source, ResolvedExplosionConfig resolved) {
        return computeAndFire(world, center, power, source, resolved, Blast.PLAIN);
    }

    private @Nullable ExplosionEvent computeAndFire(MechanicsWorld world, Point center, float power,
                                                    @Nullable Entity source, ResolvedExplosionConfig resolved, Blast blast) {
        // selected against INTACT geometry, before any damage; exposure rays meet those blocks too unless the
        // profile lets them see the crater (exposureAfterBreak)
        List<Point> blocks = resolved.blockBreaking() == null ? new ArrayList<>()
                : ExplosionBlocks.select(world, center, power, resolved.blockBreaking(), context(world, center, source));
        Set<Point> cleared = resolved.exposureAfterBreak() && !blocks.isEmpty() ? Set.copyOf(blocks) : null;
        List<ExplosionEvent.Target> targets = computeTargets(world, center, power, source, resolved, cleared, blast.damagesEntities());
        ExplosionEvent event = new ExplosionEvent(world, center, power, source, resolved.fire(), targets, blocks);
        EventDispatcher.call(event);
        return event.isCancelled() ? null : event;
    }

    private List<ExplosionEvent.Target> computeTargets(MechanicsWorld world, Point center, float power,
                                                       @Nullable Entity source, ResolvedExplosionConfig resolved,
                                                       @Nullable Set<Point> cleared, boolean damages) {
        List<ExplosionEvent.Target> targets = new ArrayList<>();
        double doubleRadius = power * 2.0;
        if (doubleRadius <= 0.0) return targets;
        for (Entity entity : world.nearbyEntities(center, doubleRadius + 1.0)) { // coarse query; the distance gate below is authoritative
            // sourceless = the exploding world itself acts
            if (source != null ? !WorldPolicy.canAffect(source, entity) : !MechanicsWorld.of(entity).equals(world)) continue;
            boolean living = entity instanceof LivingEntity;
            boolean kbTarget = isKnockbackTarget(entity, resolved);
            // reach is the DEFAULT rule, not the configured one: narrowing knockbackTargets says "don't push
            // this", not "the blast can't touch it" - such an entity still lands below with a null push
            boolean hurtable = entity instanceof Hurtable;
            if (!living && !hurtable && !defaultKnockbackTarget(entity)) continue;
            if (entity == source && !resolved.affectsSource()) continue;
            double distance = entity.getPosition().distance(center);
            if (distance > doubleRadius) continue;
            // default = STANDING eye even when sneaking (Hypixel); pushEye overrides (MineMen = sneak-aware getHeadHeight).
            // Non-living TNT = feet/0 (vanilla), not the 0.15 registry eye.
            double headHeight = !living ? 0.0
                    : resolved.pushEye() != null ? resolved.pushEye().apply(entity)
                    : entity.getEntityType().eyeHeight();
            Point eyeOrigin = entity.getPosition().add(0, headHeight, 0);
            // players keep intact-geometry rays: their blast KB was fitted on those, the crater read is measured on TNT only
            float exposure = resolved.exposure().of(world, center, entity, living ? null : cleared, resolved.exposureGrid());
            ExplosionCalculator.Hit hit = ExplosionCalculator.compute(center, power, eyeOrigin, distance, exposure,
                    resolved.damageConstant(), resolved.floorDamage(), resolved.knockbackMultiplier());
            if (hit == null) continue;
            // a dropped item takes the blast like anything else (vanilla EntityItem.damageEntity); its own
            // health/pricing lives in the item-damage config, so the raw curve amount is what it receives
            float damage = !damages ? 0f : entity instanceof ItemEntity || hurtable ? hit.damage() : !living ? 0f
                    : resolved.damageModel().amount(
                            new DamageModel.Hit(entity, distance, exposure, hit.damage()));
            Vec push = kbTarget ? reduced(hit.knockback(), entity, distance, power, exposure, resolved) : null; // a non-KB target (mob) still takes damage, no push
            targets.add(new ExplosionEvent.Target(entity, distance, exposure, push, damage));
        }
        return targets;
    }

    private static @Nullable Vec reduced(@Nullable Vec push, Entity entity, double distance, float power, float exposure,
                                         ResolvedExplosionConfig resolved) {
        double impact = ExplosionCalculator.impact(distance, power, exposure);
        if (push == null || impact <= 0) return push;
        return push.mul(resolved.pushReduction().reduce(impact, entity) / impact);
    }

    /** Default explosion-KB targeting: players + non-living physics entities (TNT, falling blocks, items).
     *  Compose with it rather than restating it when a preset only carves out a type. */
    public static boolean defaultKnockbackTarget(@NotNull Entity entity) {
        return entity instanceof Player || (!(entity instanceof LivingEntity) && entity.hasPhysics());
    }

    /** {@link #defaultKnockbackTarget} unless {@link ExplosionConfig#knockbackTargets} overrides it. */
    private static boolean isKnockbackTarget(Entity entity, ResolvedExplosionConfig resolved) {
        Predicate<Entity> targets = resolved.knockbackTargets();
        return targets != null ? targets.test(entity) : defaultKnockbackTarget(entity);
    }

    private void applyEffects(MechanicsWorld world, Point center, float power, @Nullable Entity source,
                              @Nullable Entity directHit, List<ExplosionEvent.Target> targets, ResolvedExplosionConfig resolved, Blast blast) {
        DamageSystem damage = services.damage();
        KnockbackSystem knockback = services.knockback();
        // Two phases so the visual explosion packet reaches everyone BEFORE the knockback velocity (Hypixel's order).
        Map<Player, Vec> packetPush = new HashMap<>();     // i-frame push, client-applied from each player's explosion packet
        List<Runnable> velocitySends = new ArrayList<>();  // fresh-hit knockback, sent after the packets
        // a held victim's damage and push are one hit; the explosion packet between them goes out at once (Hypixel)
        List<HitHold.Scope> holds = new ArrayList<>();
        try {
            for (ExplosionEvent.Target target : targets) {
                HitHold.Scope hold = holdFor(damage, target, source, center, resolved);
                if (hold == null) {
                    affect(target, damage, power, source, directHit, center, resolved, knockback, packetPush, velocitySends::add);
                    continue;
                }
                holds.add(hold);
                hold.run(() -> affect(target, damage, power, source, directHit, center, resolved, knockback, packetPush,
                        send -> velocitySends.add(() -> hold.run(send))));
            }
            for (Player player : world.watchers()) {
                player.sendPacket(packet(center, power, blast));
                Vec push = packetPush.get(player);
                if (push != null) player.sendPacket(impulse(player, push));
            }
            velocitySends.forEach(Runnable::run);
        } finally {
            holds.forEach(HitHold.Scope::close);
        }
    }

    private @Nullable HitHold.Scope holdFor(@Nullable DamageSystem damage, ExplosionEvent.Target target,
                                            @Nullable Entity source, Point center, ResolvedExplosionConfig resolved) {
        if (damage == null || !(target.entity() instanceof PolypPlayer player)) return null;
        PacketDelay delay = damage.holdFor(explosionDamage(player, source, center, target.damage(), resolved.damageBypass()));
        return delay != null ? HitHold.open(player, delay) : null;
    }

    private void affect(ExplosionEvent.Target target, @Nullable DamageSystem damage, float power, @Nullable Entity source,
                        @Nullable Entity directHit, Point center, ResolvedExplosionConfig resolved,
                        @Nullable KnockbackSystem knockback, Map<Player, Vec> packetPush, Consumer<Runnable> velocitySends) {
        Entity entity = target.entity();
        Vec push = target.knockback();
        DamageSystem.DamageOutcome outcome = damageTarget(damage, target, source, center, resolved.damageBypass(), resolved);
        if (entity instanceof Player player) {
            if (DamageSystem.isImmune(player) || gatedByImpactFloor(player, directHit, target, power, resolved)) return;
            queuePlayerKnockback(player, push, outcome, center, source, resolved, knockback, packetPush, velocitySends);
        } else if (push != null && knockback != null) {
            // vanilla ADDS the push; the ~0.7 seen on a landed TNT is its own ground friction, not a scale
            entity.setVelocity(entity.getVelocity().add(perSecond(push)));
        }
        if (entity instanceof ProjectileEntity shot && resolved.redirects() != null && resolved.redirects().test(entity)) {
            shot.reassignShooter(owner(source));
        }
    }

    // the blast's damage-source entity: a shot's shooter, a TNT's igniter
    private static @Nullable Entity owner(@Nullable Entity source) {
        if (source instanceof ProjectileEntity shot) return shot.getShooter();
        if (source instanceof PrimedTnt tnt) return tnt.igniter();
        return source;
    }

    /** {@code BLOCKED} for a non-living target or no damage. */
    private DamageSystem.DamageOutcome damageTarget(@Nullable DamageSystem damage, ExplosionEvent.Target target,
                                                    @Nullable Entity source, Point center, @Nullable Bypass bypass) {
        return damageTarget(damage, target, source, center, bypass, null);
    }

    private DamageSystem.DamageOutcome damageTarget(@Nullable DamageSystem damage, ExplosionEvent.Target target,
                                                    @Nullable Entity source, Point center, @Nullable Bypass bypass,
                                                    @Nullable ResolvedExplosionConfig resolved) {
        if (target.entity() instanceof ItemEntity item && target.damage() > 0f) {
            ItemDamageSystem items = services.items();
            // per-blast item price (MineMen: fireball 2, TNT 3 against vanilla health 5); unset = the curve
            if (items != null) items.hurt(item, ItemDamageSystem.EXPLOSION,
                    resolved != null && resolved.itemDamage() != null ? resolved.itemDamage().floatValue() : target.damage());
            return DamageSystem.DamageOutcome.BLOCKED; // items never enter the living damage pipeline
        }
        if (damage == null || !(target.entity() instanceof LivingEntity || target.entity() instanceof Hurtable)
                || target.damage() <= 0f) return DamageSystem.DamageOutcome.BLOCKED;
        return damage.apply(explosionDamage(target.entity(), source, center, target.damage(), bypass));
    }

    /** Hypixel gate: the direct-hit player below the falloff impact floor gets no explosion KB (bystanders + block hits are never gated). */
    private static boolean gatedByImpactFloor(Player player, @Nullable Entity directHit, ExplosionEvent.Target target,
                                              float power, ResolvedExplosionConfig resolved) {
        Double floor = resolved.knockbackImpactFloor();
        return player == directHit && floor != null
                && ExplosionCalculator.impact(target.distance(), power, target.exposure()) < floor;
    }

    /** The push always reaches the player (bypasses i-frames); only the wire path differs per config. */
    private void queuePlayerKnockback(Player player, @Nullable Vec push, DamageSystem.DamageOutcome outcome, Point center,
                                      @Nullable Entity source, ResolvedExplosionConfig resolved, @Nullable KnockbackSystem knockback,
                                      Map<Player, Vec> packetPush, Consumer<Runnable> velocitySends) {
        if (knockback != null && resolved.baseKnockback() > 0.0) {
            // Hypixel: radial base (toward feet+baseHeight) + push as one velocity; the explosion packet stays motion-less
            Vec base = radialBase(player.getPosition(), center, resolved.baseKnockback(), resolved.baseHeight(), baseScale(player, center, resolved));
            Vec velocity = perSecond(push != null ? base.add(push) : base);
            velocitySends.accept(() -> knockback.deliver(player, velocity));
        } else if (push != null) {
            if (outcome == DamageSystem.DamageOutcome.FRESH_DAMAGE && knockback != null && source != null) {
                KnockbackConfig damageKb = resolved.damageKnockback() != null ? resolved.damageKnockback() : Knockback.melee();
                Vec impulse = perSecond(push);
                velocitySends.accept(() -> knockback.apply(new KnockbackSnapshot(player, false, source, null, null, damageKb), impulse)); // a() fold, then push
            } else if (resolved.packetPush()) {
                packetPush.put(player, push); // i-frame: rides the explosion packet, not a velocity packet
            } else if (knockback != null && outcome != DamageSystem.DamageOutcome.BLOCKED) {
                // velocity-only (MineMen): push ADDED to the tracked motion (a same-tick contact KB is already folded in)
                velocitySends.accept(() -> knockback.deliver(player, perSecond(trackedMotion(player).add(push))));
            }
        }
    }

    /** Explosion model vectors are blocks/tick (vanilla); the {@link KnockbackSystem} wire boundary takes blocks/second. */
    private static Vec perSecond(Vec perTick) {
        return perTick.mul(ServerProperties.SERVER_TICKS_PER_SECOND.get());
    }

    /** The victim's server-tracked motion (b/t): players via the profile's {@link VelocityRule} (MotionTracker), non-players their own velocity. */
    private Vec trackedMotion(Entity entity) {
        return VelocityRule.tracked(entity, services);
    }

    /** Radial base toward {@code height} above {@code position} (the entity's feet), ×{@code magnitude}, per-axis-shaped by {@code scale}. */
    private static Vec radialBase(Point position, Point center, double magnitude, double height, RadialScale scale) {
        Point body = position.add(0, height, 0);
        Vec u = Directions.unit3D(body.x() - center.x(), body.y() - center.y(), body.z() - center.z(), 1.0e-7);
        return u == null ? Vec.ZERO : scale.apply(magnitude, u);
    }

    // read before the blast clears blocks: a ladder it breaks under the feet still counts
    private static RadialScale baseScale(Player player, Point center, ResolvedExplosionConfig resolved) {
        RadialScale overAir = resolved.baseScaleOverAir(), underFeet = resolved.baseScaleUnderFeet();
        if (overAir == null && underFeet == null) return resolved.baseScale();
        Point feet = player.getPosition(); // the feet's center, not the box
        if (MechanicsWorld.of(player).getBlock(feet.blockX(), feet.blockY() - 1, feet.blockZ()).air()) {
            return overAir != null ? overAir : resolved.baseScale();
        }
        return underFeet != null && center.y() < feet.y() ? underFeet : resolved.baseScale();
    }

    private void applyDamage(@Nullable Entity source, Point center, List<ExplosionEvent.Target> targets, @Nullable Bypass bypass) {
        DamageSystem damage = services.damage();
        for (ExplosionEvent.Target target : targets) damageTarget(damage, target, source, center, bypass);
    }

    private static DamageSnapshot explosionDamage(Entity target, @Nullable Entity source, Point center, float amount, @Nullable Bypass bypass) {
        DamageSnapshot snap = DamageSnapshot.of(target, ExplosionDamage.INSTANCE).withSource(source).withPoint(center).withAmount(amount);
        return bypass != null ? snap.withBypass(bypass) : snap;
    }

    private static ExplosionPacket packet(Point center, float power, Blast blast) {
        return new ExplosionPacket(center, power, 0, blast.particle(), blast.sound(), WeightedList.of());
    }

    // 26.4 moved the push off the explosion packet; still added client-side
    private static EntityImpulsePacket impulse(Player player, Vec push) {
        return new EntityImpulsePacket(player.getEntityId(), push);
    }

    /** An {@link ExplosionSupplier} routing {@code instance.explode(...)} through this system (no source; breaks no blocks). */
    public ExplosionSupplier supplier() {
        return (x, y, z, strength, data) -> new RoutedExplosion(this, x, y, z, strength);
    }

    public EventNode<@NotNull Event> node() { return node; }
    public @Nullable ExplosionConfig config() { return config; }

    /** Installs at the global {@code EXPLOSION} profile, else the modern-vanilla baseline (never inert - a null config resolves to vanilla TNT). */
    public static ExplosionSystem install(Polyp polyp) {
        return install(polyp, polyp.profiles().resolve(null, MechanicsKeys.EXPLOSION));
    }

    public static ExplosionSystem install(Polyp polyp, @Nullable ExplosionConfig config) {
        return polyp.installModule(new ExplosionSystem(polyp, config));
    }

    private static final class RoutedExplosion extends Explosion {
        private final ExplosionSystem system;

        RoutedExplosion(ExplosionSystem system, float x, float y, float z, float strength) {
            super(x, y, z, strength);
            this.system = system;
        }

        @Override protected List<Point> prepare(Instance instance) { return List.of(); }

        @Override public void apply(Instance instance) {
            system.explode(instance, new Vec(getCenterX(), getCenterY(), getCenterZ()), getStrength());
        }
    }
}
