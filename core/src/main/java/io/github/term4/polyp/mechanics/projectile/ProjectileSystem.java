package io.github.term4.polyp.mechanics.projectile;

import io.github.term4.polyp.mechanics.projectile.types.FireworkRocket;
import io.github.term4.polyp.mechanics.projectile.types.LingeringPotion;
import io.github.term4.polyp.mechanics.projectile.types.ProjectileTypeConfig.LauncherWear;
import net.minestom.server.entity.EquipmentSlot;
import net.minestom.server.entity.PlayerHand;
import io.github.term4.polyp.entity.Corpses;
import io.github.term4.polyp.mechanics.projectile.types.SpectralArrow;
import io.github.term4.polyp.mechanics.projectile.types.ThrownTrident;
import io.github.term4.polyp.world.MechanicsWorld;
import io.github.term4.polyp.MechanicsKeys;
import io.github.term4.polyp.ScopedSystem;
import io.github.term4.polyp.Polyp;
import io.github.term4.polyp.Services;
import io.github.term4.polyp.api.event.projectile.ProjectileLaunchEvent;
import io.github.term4.polyp.mechanics.projectile.ProjectileConfigResolver.ProjectileContext;
import io.github.term4.polyp.mechanics.projectile.ProjectileConfigResolver.ResolvedFlight;
import io.github.term4.polyp.mechanics.projectile.entities.arrow.ArrowEntity;
import io.github.term4.polyp.mechanics.projectile.entities.FireballEntity;
import io.github.term4.polyp.mechanics.projectile.entities.FishingBobberEntity;
import io.github.term4.polyp.mechanics.projectile.entities.ManagedProjectile;
import io.github.term4.polyp.mechanics.projectile.entities.ProjectileEntity;
import io.github.term4.polyp.mechanics.projectile.shootables.Bow;
import io.github.term4.polyp.mechanics.projectile.shootables.FishingRod;
import io.github.term4.polyp.mechanics.projectile.shootables.Shootable;
import io.github.term4.polyp.config.FieldValue;
import io.github.term4.polyp.mechanics.projectile.types.Arrow;
import io.github.term4.polyp.mechanics.projectile.types.Egg;
import io.github.term4.polyp.mechanics.projectile.types.Fireball;
import io.github.term4.polyp.mechanics.projectile.types.WindCharge;
import io.github.term4.polyp.mechanics.projectile.types.FishingBobber;
import io.github.term4.polyp.mechanics.projectile.types.Pearl;
import io.github.term4.polyp.mechanics.projectile.types.ProjectileType;
import io.github.term4.polyp.mechanics.projectile.types.ProjectileTypeConfig;
import io.github.term4.polyp.mechanics.projectile.types.ProjectileTypeConfig.PhysicsOrder;
import io.github.term4.polyp.mechanics.projectile.types.Snowball;
import io.github.term4.polyp.mechanics.projectile.types.IceBall;
import io.github.term4.polyp.mechanics.projectile.types.SplashPotion;
import io.github.term4.polyp.tracking.motion.LegacyVelocity;
import io.github.term4.polyp.tracking.motion.MotionTracker;
import io.github.term4.polyp.mechanics.attribute.catalog.enchant.Flame;
import io.github.term4.polyp.mechanics.attribute.catalog.enchant.Power;
import io.github.term4.polyp.mechanics.attribute.catalog.enchant.Punch;
import io.github.term4.polyp.util.Directions;
import io.github.term4.polyp.item.ItemNbt;
import io.github.term4.polyp.item.Enchants;
import io.github.term4.polyp.util.tick.TickScaler;
import net.kyori.adventure.key.Key;
import net.kyori.adventure.nbt.BinaryTagTypes;
import net.kyori.adventure.nbt.CompoundBinaryTag;
import net.kyori.adventure.nbt.DoubleBinaryTag;
import net.kyori.adventure.nbt.ListBinaryTag;
import net.minestom.server.MinecraftServer;
import net.minestom.server.collision.Aerodynamics;
import net.minestom.server.coordinate.Pos;
import net.minestom.server.coordinate.Vec;
import net.minestom.server.entity.Entity;
import net.minestom.server.event.Event;
import net.minestom.server.event.EventDispatcher;
import net.minestom.server.event.EventFilter;
import net.minestom.server.event.EventNode;
import net.minestom.server.event.player.PlayerSpawnEvent;
import net.minestom.server.event.trait.PlayerEvent;
import net.minestom.server.event.entity.EntityAttackEvent;
import net.minestom.server.entity.Player;
import net.minestom.server.instance.Instance;
import net.minestom.server.item.ItemStack;
import net.minestom.server.network.NetworkBuffer;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.Function;

/**
 * Projectile system: resolves a {@link ProjectileSnapshot} into a spawn + velocity, fires {@link ProjectileLaunchEvent},
 * and spawns the entity. Every registered type's item trigger mounts at install; a click launches only where
 * {@link #armed}.
 */
public final class ProjectileSystem extends ScopedSystem<ProjectileConfig> {

    /** This system's identity for per-module TPS scaling (its {@code referenceTps} feel-baseline). */
    public static final Key KEY = Key.key("polyp:projectile");

    private final Services services;
    private final EventNode<@NotNull Event> node;
    private final Map<Key, ProjectileType> types = new ConcurrentHashMap<>();
    private final Map<Key, Runnable> mounted = new ConcurrentHashMap<>(); // key -> that mount's teardown
    private final Set<Key> enabled = ConcurrentHashMap.newKeySet();

    public ProjectileSystem(Polyp polyp, ProjectileConfig config) {
        super(polyp, MechanicsKeys.PROJECTILES, config);
        Corpses.install();
        this.services = polyp.services();
        this.node = EventNode.all("polyp:projectile");
        node.addListener(EntityAttackEvent.class, e -> {
            if (!(e.getTarget() instanceof ProjectileEntity target)) return;
            // viewing is not being: a spectator's punch must not steer what it only watches
            if (e.getEntity() instanceof Player p && MechanicsWorld.viewed(p) != MechanicsWorld.of(p)) return;
            // the attacker's partition is not the projectile's: land the redirect on its own tick
            Entity by = e.getEntity();
            target.scheduler().scheduleNextTick(() -> { if (!target.isRemoved()) target.deflectBy(by); });
        });
        node.addListener(PlayerSpawnEvent.class, e -> mountLaunchers(configFor(e.getPlayer())));
    }

    public EventNode<@NotNull Event> node() { return node; }

    /** Launches a projectile from a snapshot. {@code null} if the type is disabled, cancelled, or the shooter has no instance. */
    public @Nullable ProjectileEntity launch(ProjectileSnapshot snap) {
        ProjectileContext ctx = contextFor(snap);
        ProjectileTypeConfig effectiveConfig = ctx.typeConfig();
        ResolvedFlight flight = ProjectileConfigResolver.resolveFlight(effectiveConfig, ctx);
        if (!flight.enabled()) return null;
        return launch(ctx.snap(), effectiveConfig, flight);
    }

    /** First flight step, run by click handlers: in the click's own tick (1.8 drains use-item before the entity
     *  update, so a point-blank pearl impacts on the throw tick), after every entity already there has moved, as
     *  1.8 updates a new entity last. Call after any post-launch stamps; no-op while the spawn is still resolving
     *  (unloaded chunk) or when the type's {@code launchTickStep} is off. */
    public void firstStep(@Nullable ProjectileEntity entity) {
        if (entity == null || !entity.launchTickStep()) return;
        Entity shooter = entity.getShooter();
        // an own clock has no hook after its entity pass: those step at once
        if (MechanicsWorld.externallyTicked(entity) || shooter != null && MechanicsWorld.externallyTicked(shooter)) {
            stepNow(entity);
            return;
        }
        // a fireball stepping inside the click caught a pearl thrown the tick before (the instant catch)
        MinecraftServer.getSchedulerManager().scheduleEndOfTick(() -> stepNow(entity));
    }

    private static void stepNow(ProjectileEntity entity) {
        if (entity.isRemoved() || entity.getInstance() == null) return;
        entity.tick(System.nanoTime()); // nanos: the unit every other tick of this entity gets from the server dispatcher
    }

    /** The flight values {@link #launch} would use for {@code snap} - a launcher reading one knob (the bow's {@code critChance}) without re-resolving by hand. */
    public ResolvedFlight resolveFlight(ProjectileSnapshot snap) {
        ProjectileContext ctx = contextFor(snap);
        return ProjectileConfigResolver.resolveFlight(ctx.typeConfig(), ctx);
    }

    /** Wears the item in {@code hand} for one {@code snap} launched. */
    public void wearLauncher(Player player, PlayerHand hand, ProjectileSnapshot snap) {
        var durability = services.durability();
        LauncherWear wear = launcherWear(snap);
        if (durability == null || wear == null || wear.amount() == 0) return;
        EquipmentSlot slot = hand == PlayerHand.MAIN ? EquipmentSlot.MAIN_HAND : EquipmentSlot.OFF_HAND;
        if (wear.keepsLastPoint()) durability.damageWithoutBreaking(player, slot, wear.amount());
        else durability.damage(player, slot, wear.amount());
    }

    /** {@code nextDamageWillBreak} on a launcher whose {@code snap} keeps its last point. */
    public boolean launcherSpent(Player player, ItemStack launcher, ProjectileSnapshot snap) {
        var durability = services.durability();
        LauncherWear wear = launcherWear(snap);
        return durability != null && wear != null && wear.keepsLastPoint() && durability.nextWillBreak(player, launcher);
    }

    private @Nullable LauncherWear launcherWear(ProjectileSnapshot snap) {
        return knob(snap, tc -> tc.launcherWear);
    }

    /** One type knob as {@code snap} resolves it, for a launcher that needs it before the launch. */
    public <T> @Nullable T knob(ProjectileSnapshot snap, Function<ProjectileTypeConfig, @Nullable FieldValue<ProjectileContext, T>> field) {
        ProjectileContext ctx = contextFor(snap);
        return FieldValue.resolve(field.apply(ctx.typeConfig()), ctx);
    }

    /** Whether hooks cast in {@code player}'s scope move through water as 1.8's do. */
    public boolean legacyHook(Player player) {
        if (!armed(FishingBobber.KEY, player)) return false;
        ProjectileContext ctx = contextFor(ProjectileSnapshot.of(player, FishingBobber.INSTANCE));
        ProjectileTypeConfig config = ctx.typeConfig();
        return FieldValue.resolve(config.hookWater, ctx, Boolean.TRUE)
                && FieldValue.resolve(config.physicsOrder, ctx, PhysicsOrder.DRAG_AFTER_MOVE) == PhysicsOrder.DRAG_AFTER_MOVE;
    }

    private ProjectileContext contextFor(ProjectileSnapshot snap) {
        return ProjectileContext.of(snap.config() != null ? snap : snap.withConfig(configFor(snap.shooter())), services);
    }

    private @Nullable ProjectileEntity launch(ProjectileSnapshot working, ProjectileTypeConfig effectiveConfig, ResolvedFlight flight) {
        Entity shooter = working.shooter();
        Instance instance = shooter.getInstance();
        if (instance == null) return null;

        Pos spawnPos = working.spawnPos() != null ? working.spawnPos() : spawnPos(shooter, flight);
        Vec velocity = working.velocity() != null ? working.velocity() : launchVelocity(shooter, flight, working.power(), working.aimTurn());

        ProjectileEntity entity = working.type().createEntity(shooter, working, effectiveConfig);
        stampFlight(entity, flight, working);

        MechanicsWorld world = MechanicsWorld.of(shooter);
        ProjectileLaunchEvent event = new ProjectileLaunchEvent(working, entity, flight, world, spawnPos, velocity);
        EventDispatcher.call(event);
        if (event.isCancelled()) return null;
        ProjectileBehavior behavior = event.behavior();
        if (behavior != null && entity instanceof ManagedProjectile mp) mp.setBehavior(behavior);
        stampWorldSeams(entity, working, effectiveConfig, flight, behavior);

        // snap the spawn state onto what the predicting client decodes (per WireGrid); server-authoritative
        // projectiles (fireball) keep full precision - the 1/32 truncation leaked horizontal KB
        Vec spawnVel = event.velocity();
        Pos spawnAt = event.spawnPos().withView(Directions.yaw(spawnVel), Directions.pitch(spawnVel));
        boolean lockstep = flight.wireLockstep() != null ? flight.wireLockstep() : flight.velocitySyncInterval() <= 0;
        if (lockstep) {
            boolean legacy = flight.wireGrid() == ProjectileTypeConfig.WireGrid.LEGACY_1_8;
            if (legacy) spawnAt = quantizeToWireGrid(spawnAt);
            spawnVel = quantizeToWireVelocity(spawnVel, legacy);
        }
        entity.setVelocityBt(spawnVel);
        entity.setSpawnPosition(spawnAt);
        world.spawn(entity, spawnAt);
        return entity;
    }

    /**
     * Fork-copy + save-descriptor stamps, velocity read at copy/save time. Bobbers get none: a forked/saved copy is an
     * orphan (the rod tracks ITS instance) - move a live bobber cross-world, or stamp your own re-attach logic.
     */
    private void stampWorldSeams(ProjectileEntity entity, ProjectileSnapshot working, ProjectileTypeConfig effectiveConfig,
                                 ResolvedFlight flight, @Nullable ProjectileBehavior behavior) {
        if (entity instanceof FishingBobberEntity) return;
        Entity shooter = working.shooter();
        entity.setTag(MechanicsWorld.ENTITY_COPY, () -> {
            ProjectileEntity copy = working.type().createEntity(shooter, working, effectiveConfig);
            stampFlight(copy, flight, working);
            if (behavior != null && copy instanceof ManagedProjectile mp) mp.setBehavior(behavior);
            stampWorldSeams(copy, working, effectiveConfig, flight, behavior);
            copy.setVelocityBt(entity.velocityBt());
            copy.setSpawnPosition(entity.getPosition());
            return copy;
        });
        entity.setTag(MechanicsWorld.ENTITY_SAVE, () -> {
            Vec vel = entity.velocityBt();
            CompoundBinaryTag.Builder out = CompoundBinaryTag.builder().putString("id", "polyp:projectile")
                    .putString("type", working.type().key().asString())
                    .putDouble("power", working.power())
                    .put("vel", ListBinaryTag.builder(BinaryTagTypes.DOUBLE)
                            .add(DoubleBinaryTag.doubleBinaryTag(vel.x()))
                            .add(DoubleBinaryTag.doubleBinaryTag(vel.y()))
                            .add(DoubleBinaryTag.doubleBinaryTag(vel.z())).build());
            if (working.item() != null) out.put("item", ItemNbt.encode(working.item()));
            if (shooter != null) out.putString("shooter", shooter.getUuid().toString());
            return out.build();
        });
    }

    /**
     * Load-side reviver for {@code "polyp:projectile"} descriptors: the launch build path minus the event and spawn.
     * {@code null} if the type key is unknown to this server.
     */
    public @Nullable ProjectileEntity fromSave(@NotNull CompoundBinaryTag data) {
        ProjectileType type = ProjectileType.byKey(Key.key(data.getString("type")));
        if (type == null) return null;
        String uuid = data.getString("shooter");
        Entity shooter = uuid.isEmpty() ? null
                : MinecraftServer.getConnectionManager().getOnlinePlayerByUuid(UUID.fromString(uuid));
        ItemStack item = data.get("item") != null ? ItemNbt.decode(data.get("item")) : null;
        ProjectileSnapshot snap = new ProjectileSnapshot(shooter, type, item, data.getDouble("power"),
                null, null, configFor(shooter), null);
        ProjectileContext ctx = ProjectileContext.of(snap, services);
        ProjectileTypeConfig effectiveConfig = ctx.typeConfig();
        ResolvedFlight flight = ProjectileConfigResolver.resolveFlight(effectiveConfig, ctx);
        ProjectileEntity entity = type.createEntity(shooter, snap, effectiveConfig);
        stampFlight(entity, flight, snap);
        stampWorldSeams(entity, snap, effectiveConfig, flight, null);
        ListBinaryTag vel = data.getList("vel", BinaryTagTypes.DOUBLE);
        if (vel.size() == 3) entity.setVelocityBt(new Vec(vel.getDouble(0), vel.getDouble(1), vel.getDouble(2)));
        return entity;
    }

    /** Truncates to the 1.8 wire grid (1/32) so the server simulates from where a 1.8 client predicts. */
    private static Pos quantizeToWireGrid(Pos p) {
        return new Pos((int) (p.x() * 32.0) / 32.0, (int) (p.y() * 32.0) / 32.0, (int) (p.z() * 32.0) / 32.0, p.yaw(), p.pitch());
    }

    /**
     * Snaps a spawn velocity (client b/t) onto what the client decodes: the spawn packet's LP encoding, plus the Via
     * re-encode to 1.8 shorts. Neither encode is invertible, so iterate to a fixed point - re-encoding the sim value
     * must reproduce it, or the sim runs a wire unit off the client's.
     */
    private static Vec quantizeToWireVelocity(Vec bt, boolean legacyShorts) {
        Vec v = bt;
        // the LP grid step is ~0.49 short steps, so the short truncation can cascade down ~11 consecutive wire units
        for (int i = 0; i < 32; i++) {
            byte[] wire = NetworkBuffer.makeArray(NetworkBuffer.LP_VECTOR3, v);
            Vec decoded = NetworkBuffer.wrap(wire, 0, wire.length).read(NetworkBuffer.LP_VECTOR3);
            if (legacyShorts) decoded = new Vec(
                    LegacyVelocity.snapAxisBt(decoded.x(), LegacyVelocity.DEFAULT_CAP),
                    LegacyVelocity.snapAxisBt(decoded.y(), LegacyVelocity.DEFAULT_CAP),
                    LegacyVelocity.snapAxisBt(decoded.z(), LegacyVelocity.DEFAULT_CAP));
            if (decoded.equals(v)) return v;
            v = decoded;
        }
        return v;
    }

    private static void stampFlight(ProjectileEntity entity, ResolvedFlight flight, ProjectileSnapshot snap) {
        // pre-spawn: the entity resolves no scope yet, so its windows scale in the shooter's (see scopeSubject)
        Entity scope = snap.shooter() != null ? snap.shooter() : entity;
        entity.setBoundingBox(flight.boundingBox().width(), flight.boundingBox().height(), flight.boundingBox().depth());
        entity.setAerodynamics(new Aerodynamics(flight.gravity(), flight.horizontalDrag(), flight.verticalDrag()));
        entity.setWaterPhysics(flight.waterDrag(), flight.waterPush(), flight.waterModel());
        entity.setLegacyBlockRay(flight.legacyBlockRay());
        entity.setPassedBodySkipsBlocks(flight.passedBodySkipsBlocks());
        entity.setBroadcastMovement(flight.broadcastMovement());
        entity.setSynchronizationTicks(TickScaler.clientTicks(scope, flight.syncInterval()));
        entity.setVelocitySyncInterval(TickScaler.clientTicks(scope, flight.velocitySyncInterval()));
        // Minestom seeds nextSynchronizationTick at 20 and setSynchronizationTicks doesn't reset it - a denser
        // cadence would stay silent until tick 20
        if (flight.syncInterval() > 0 || flight.velocitySyncInterval() > 0) entity.synchronizeNextTick();
        entity.setShooterImmunityTicks(TickScaler.duration(scope, flight.shooterImmunityTicks(), KEY));
        entity.setStuckDespawnTicks(TickScaler.duration(scope, flight.stuckDespawnTicks(), KEY));
        entity.setEntityHitGrow(flight.entityHitGrow());
        entity.setEntityHitGrowRamp(flight.entityHitGrowRamp());
        entity.setPhysicsOrder(flight.physicsOrder());
        entity.setLeftOwnerImmunity(flight.leftOwnerImmunity());
        entity.setDespawnsOutsideHeight(flight.despawnsOutsideHeight());
        entity.setShooterDeathDespawnTicks(flight.shooterDeathDespawnTicks() < 0 ? -1
                : TickScaler.duration(scope, flight.shooterDeathDespawnTicks(), KEY));
        entity.setStickPullback(flight.stickPullback());
        if (entity instanceof ManagedProjectile mp) {
            mp.setBehavior(snap.behavior() != null ? snap.behavior() : flight.behavior());
        }
        if (entity instanceof ArrowEntity arrow) {
            arrow.setShakeTicks(flight.shakeTicks());
            if (flight.pickupBox() != null) arrow.setPickupBox(flight.pickupBox());
        }
        entity.setLaunchTickStep(flight.launchTickStep());
        if (entity instanceof FireballEntity fireball) {
            fireball.setExplosionPower((float) flight.explosionPower());
            fireball.setIgnition(flight.coastTicks(), flight.cruiseSpeed());
        }
        // any projectile, not just bows - a preset may put Power/Punch/Flame on other launch items
        entity.setProjectileEnchants(Enchants.level(snap.item(), Power.KEY), Enchants.level(snap.item(), Punch.KEY), Enchants.level(snap.item(), Flame.KEY));
    }

    private static Pos spawnPos(Entity shooter, ResolvedFlight cfg) {
        Pos eye = shooter.getPosition().add(0, shooter.getEyeHeight(), 0);
        Vec aim = eye.direction();
        Vec right = Directions.rightOf(eye.yaw());
        double side = cfg.spawnOffsetSideways();
        return eye.add(aim.x() * cfg.spawnOffsetForward() + right.x() * side, cfg.spawnOffsetVertical(),
                aim.z() * cfg.spawnOffsetForward() + right.z() * side);
    }

    private Vec launchVelocity(Entity shooter, ResolvedFlight cfg, double power, float aimTurn) {
        Pos view = shooter.getPosition();
        Vec aim = cfg.launchPitchOffset() != 0
                ? Directions.headingWithPitchOffset(view.yaw(), view.pitch(), cfg.launchPitchOffset())
                : view.direction();
        // Entity.getUpVector: the view pitched 90 up
        if (aimTurn != 0) aim = Directions.rotateAbout(aim, view.withPitch(view.pitch() - 90).direction(), aimTurn);
        Vec vel = aim.mul(cfg.speed() * power);
        double bias = cfg.spreadBias();
        if (cfg.spread() > 0 || bias != 0) {
            double len = vel.length();
            if (len > 0) {
                Vec dir = vel.div(len);
                if (cfg.spread() > 0) {
                    ThreadLocalRandom r = ThreadLocalRandom.current();
                    SpreadShape shape = cfg.spreadShape();
                    dir = dir.add(shape.sample(r) * cfg.spread(), shape.sample(r) * cfg.spread(), shape.sample(r) * cfg.spread());
                }
                if (bias != 0) dir = dir.add(bias, bias, bias);
                vel = dir.mul(len);
            }
        }
        double mh = cfg.momentumHorizontal(), mv = cfg.momentumVertical();
        if (mh != 0 || mv != 0) {
            // fold a fraction of the shooter's velocity (26.1 shootFromRotation)
            Vec sv = MotionTracker.positionDelta(shooter);
            vel = vel.add(sv.x() * mh, sv.y() * mv, sv.z() * mh);
        }
        return vel;
    }

    /** Registers a type (data only; not enabled). No-op if its key is already registered. */
    public ProjectileSystem register(ProjectileType type) { types.putIfAbsent(type.key(), type); return this; }

    public @Nullable ProjectileType get(Key key) { return types.get(key); }
    public boolean contains(Key key) { return types.containsKey(key); }
    /** Whether {@link #enable} forced the type on (scope-independent). */
    public boolean isEnabled(Key key) { return enabled.contains(key); }

    /** Click-trigger gate: force-{@link #enable}d, or the scope's config carries a {@code typeConfigs} entry. Never gates {@link #launch}. */
    public boolean armed(Key key, @Nullable Entity shooter) {
        return enabled.contains(key) || configFor(shooter).typeConfig(key) != null;
    }

    /** Force-enables a registered type in every scope and wires its trigger. Idempotent; throws for an unregistered key (catches preset typos). */
    public void enable(Key key) {
        ProjectileType type = types.get(key);
        if (type == null) throw new IllegalArgumentException("No projectile type registered for " + key.asString());
        mount(type);
        enabled.add(key);
    }

    /** Clears the force-enable and tears down the type's trigger, every scope. Idempotent. */
    public void disable(Key key) {
        ProjectileType type = types.get(key);
        enabled.remove(key);
        Runnable unmount = mounted.remove(key);
        if (unmount != null) unmount.run();
    }

    private final List<Runnable> teardown = new CopyOnWriteArrayList<>();

    /** Run when this system is uninstalled: a launcher's work outside {@link #node()}. */
    public void onUninstall(Runnable r) { teardown.add(r); }

    /** The types are singletons; the mounts are this system's, so a teardown unmounts them. */
    @Override public void uninstall() {
        for (Key key : List.copyOf(mounted.keySet())) disable(key);
        for (Runnable r : teardown) r.run();
        teardown.clear();
    }

    private static final List<Shootable> DEFAULT_LAUNCHERS = List.of(new Bow(), new FishingRod());
    private final Map<Shootable, Boolean> launchers = new ConcurrentHashMap<>();

    private static List<Shootable> launchersOf(ProjectileConfig cfg) {
        return cfg.shootables().isEmpty() ? DEFAULT_LAUNCHERS : cfg.shootables();
    }

    /** Whether {@code player}'s scope lists {@code launcher}; a config that lists none has the bow and the rod. */
    public boolean carries(Player player, Shootable launcher) {
        return launchersOf(configFor(player)).contains(launcher);
    }

    /** Mounts what {@code changed}'s scope lists, or every online player's. A mounted launcher stays, silent where no scope lists it. */
    public void profileChanged(@Nullable Player changed) {
        if (changed != null) {
            mountLaunchers(configFor(changed));
            return;
        }
        for (Player p : MinecraftServer.getConnectionManager().getOnlinePlayers()) mountLaunchers(configFor(p));
    }

    private void mountLaunchers(ProjectileConfig cfg) {
        for (Shootable launcher : launchersOf(cfg)) {
            launchers.computeIfAbsent(launcher, l -> {
                EventNode<@NotNull Event> own = EventNode.event("polyp:launcher", EventFilter.ALL,
                        e -> !(e instanceof PlayerEvent pe) || carries(pe.getPlayer(), l));
                l.install(own, this);
                node.addChild(own);
                return true;
            });
        }
    }

    private void mount(ProjectileType type) {
        mounted.computeIfAbsent(type.key(), key -> {
            Runnable unmount = type.enable(this, polyp);
            return unmount != null ? unmount : () -> {};
        });
    }

    /** Registers the built-in vanilla projectile types (data only; not enabled). */
    public ProjectileSystem registerVanillaDefaults() {
        register(Snowball.INSTANCE);
        register(IceBall.INSTANCE);
        register(Egg.INSTANCE);
        register(Pearl.INSTANCE);
        register(Arrow.INSTANCE);
        register(SpectralArrow.INSTANCE);
        register(ThrownTrident.INSTANCE);
        register(FireworkRocket.INSTANCE);
        register(LingeringPotion.INSTANCE);
        register(Fireball.INSTANCE);
        register(WindCharge.INSTANCE);
        register(SplashPotion.INSTANCE);
        register(FishingBobber.INSTANCE);
        return this;
    }

    /** Installs reading every config off the profiles, set before or after. */
    public static ProjectileSystem install(Polyp polyp) {
        return install(polyp, ProjectileConfig.builder().build());
    }

    /** Mounts every registered type's trigger and the config's {@code shootables}; a scoped profile's mount when it first applies. Custom types register + {@link #enable} explicitly. */
    public static ProjectileSystem install(Polyp polyp, ProjectileConfig cfg) {
        ProjectileSystem system = new ProjectileSystem(polyp, cfg);
        system.registerVanillaDefaults();
        // before the install: a refused config must leave nothing registered
        system.requireTypes(cfg);
        system.requireTypes(system.config());
        polyp.installModule(system);
        for (ProjectileType type : system.types.values()) system.mount(type);
        system.mountLaunchers(cfg);
        system.profileChanged(null);
        return system;
    }

    private void requireTypes(ProjectileConfig cfg) {
        for (Key key : cfg.typeConfigs.keySet()) {
            if (!types.containsKey(key)) throw new IllegalArgumentException("No projectile type registered for " + key.asString());
        }
    }
}
