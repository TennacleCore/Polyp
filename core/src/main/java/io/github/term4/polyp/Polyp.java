package io.github.term4.polyp;

import io.github.term4.polyp.tracking.combat.CombatTracker;
import io.github.term4.polyp.mechanics.attack.AttackSystem;
import io.github.term4.polyp.mechanics.attribute.AttributeSystem;
import io.github.term4.polyp.mechanics.blocking.BlockingSystem;
import io.github.term4.polyp.mechanics.consumable.ConsumableSystem;
import io.github.term4.polyp.mechanics.containers.ContainerSystem;
import io.github.term4.polyp.mechanics.cooldown.CooldownSystem;
import io.github.term4.polyp.mechanics.damage.DamageSystem;
import io.github.term4.polyp.mechanics.durability.DurabilitySystem;
import io.github.term4.polyp.mechanics.explosion.ExplosionSystem;
import io.github.term4.polyp.mechanics.fluids.FluidSystem;
import io.github.term4.polyp.mechanics.hunger.HungerSystem;
import io.github.term4.polyp.mechanics.knockback.KnockbackSystem;
import io.github.term4.polyp.mechanics.mobs.MobsSystem;
import io.github.term4.polyp.platform.clientmods.ModContext;
import io.github.term4.polyp.platform.fixes.FixesLegacy;
import io.github.term4.polyp.platform.fixes.FixesSystem;
import io.github.term4.polyp.presets.Preset;
import io.github.term4.polyp.vri.Vri;
import io.github.term4.polyp.mechanics.projectile.ProjectileSystem;
import io.github.term4.polyp.mechanics.blocks.BlocksSystem;
import io.github.term4.polyp.mechanics.experience.Experience;
import io.github.term4.polyp.platform.clientmods.Capability;
import io.github.term4.polyp.platform.compatibility.SpectatorHud;
import io.github.term4.polyp.platform.compatibility.SpectatorMode;
import io.github.term4.polyp.mechanics.attack.FakeHits;
import io.github.term4.polyp.mechanics.attack.SwingStrikes;
import io.github.term4.polyp.platform.SharedTeam;
import io.github.term4.polyp.platform.clientmods.ClientMod;
import io.github.term4.polyp.platform.clientmods.ClientMods;
import io.github.term4.polyp.platform.clientmods.mods.AnimatiumMod;
import io.github.term4.polyp.platform.clientmods.mods.OneClientMod;
import io.github.term4.polyp.platform.clientmods.mods.ProtocolMod;
import io.github.term4.polyp.platform.compatibility.CompatCreativeGuard;
import io.github.term4.polyp.platform.compatibility.CompatPickBlock;
import io.github.term4.polyp.platform.compatibility.CompatSprint;
import io.github.term4.polyp.platform.compatibility.CompatMovement;
import io.github.term4.polyp.platform.compatibility.CompatOffhand;
import io.github.term4.polyp.platform.compatibility.CompatPlacement;
import io.github.term4.polyp.platform.compatibility.LegacyVelocityBridge;
import io.github.term4.polyp.platform.compatibility.via.ViaBridgeRpc;
import io.github.term4.polyp.platform.fixes.client.MetaFix;
import io.github.term4.polyp.platform.inventory.InventorySync;
import io.github.term4.polyp.platform.player.PolypPlayer;
import io.github.term4.polyp.platform.player.PlayerConfigApplier;
import io.github.term4.polyp.platform.player.TickPing;
import io.github.term4.polyp.platform.player.InputOrder;
import io.github.term4.polyp.tracking.AttackStrengthTracker;
import io.github.term4.polyp.tracking.ClientInfoTracker;
import io.github.term4.polyp.tracking.ClientProfile;
import io.github.term4.polyp.mechanics.movement.Gliding;
import io.github.term4.polyp.tracking.motion.MotionTracker;
import io.github.term4.polyp.tracking.SprintTracker;
import io.github.term4.polyp.tracking.Tracker;
import io.github.term4.polyp.fx.WorldSounds;
import io.github.term4.polyp.platform.player.CraftingGrid;
import io.github.term4.polyp.world.MechanicsWorld;
import io.github.term4.polyp.util.tick.TickSystem;
import io.github.term4.polyp.util.tick.TickScaler;
import io.github.term4.polyp.mechanics.attribute.catalog.EffectParticles;
import net.minestom.server.MinecraftServer;
import net.minestom.server.entity.Player;
import net.minestom.server.event.Event;
import net.minestom.server.event.EventNode;
import net.minestom.server.network.player.GameProfile;
import net.minestom.server.network.player.PlayerConnection;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.function.Consumer;
import java.util.LinkedHashMap;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.BiFunction;

/**
 * Main initialization class for the library: server-level options (trackers, metaFix), the node tree
 * ({@code polyp:root} -&gt; trackers / systems / api-events), the system registry, and scoped config profiles.
 */
public final class Polyp {

    private static final Logger LOG = LoggerFactory.getLogger(Polyp.class);
    private static final Polyp INSTANCE = new Polyp();

    /** Reads ViaVersion's connection-details plugin message ({@code vv:proxy_details}): the Via on a Velocity
     *  proxy telling the backend each player's real protocol. ViaProxy, a proxy in its own right, sends none. */
    public boolean viaConnectionDetails = true;

    public boolean installSprintTracker = true;
    /** Tracks per-entity air-time, launch state, and position-delta motion (drives knockback velocity). */
    public boolean installMotionTracker = true;
    /** The modern attack charge; without it every hit reads full strength. */
    public boolean installAttackStrengthTracker = true;
    /** Block-place + footstep sounds Minestom doesn't emit, played through the fx registry
     *  ({@code Fx.STEP}/{@code Fx.BLOCK_PLACE}); false skips the emitter entirely. */
    public boolean installWorldSounds = true;
    /** Refuse the player inventory's 2x2 grid; off for a server that crafts. */
    public boolean guardCraftingGrid = true;
    /** Removes the pose-change stutter (sneak/sprint/...) 1.9+ clients show under high ping. Requires {@link #installPlayerProvider}. */
    public boolean metaFix = true;
    /**
     * Installs {@link #playerFactory} as the player provider + scoped {@code PlayerConfig} application. To customize
     * the player class set {@link #playerFactory} instead of disabling this - the packet-level compat keys on it.
     */
    public boolean installPlayerProvider = true;
    /** Exact 1.8 knockback through the ViaBridge Velocity plugin. Opt in: a proxy without it costs one RPC timeout per player. */
    public boolean installViaBridge = false;

    /** Builds each connecting player. Swap for a {@code PolypPlayer} subclass to keep the whole
     *  {@code instanceof}-gated compat/fixes layer; read per-connect, so setting it after init works too. */
    public BiFunction<PlayerConnection, GameProfile, ? extends PolypPlayer> playerFactory = PolypPlayer::new;

    /** Client mod adapters registered at init; edit before it. Later ones go through {@link ClientMods#register}. */
    public final List<ClientMod> clientModAdapters = new ArrayList<>(List.of(new AnimatiumMod(), new OneClientMod(), ProtocolMod.cuttlefish()));

    private final EventNode<@NotNull Event> root = EventNode.all("polyp:root");
    private final EventNode<@NotNull Event> apiEvents = EventNode.all("polyp:api-events");
    private EventNode<@NotNull Event> trackersNode;

    private ClientInfoTracker clientInfo; // built first in doInit, so no call site guards it
    private ClientMods clientMods;
    private final MechanicsProfiles profiles = new MechanicsProfiles();

    private @Nullable SprintTracker sprintTracker;
    private @Nullable MotionTracker motionTracker;
    private CombatTracker combat;

    /** Installed systems, keyed by concrete type. */
    private final Map<Class<? extends MechanicsModule>, MechanicsModule> modules = new ConcurrentHashMap<>();

    private volatile boolean initialized = false;

    private Polyp() {}

    /** The JVM-wide library instance; the lookup for code that can't be handed {@link Services} (entity factories). */
    public static Polyp getInstance() { return INSTANCE; }

    /** Registers an installed system; later retrievable via {@link #module(Class)}. Called from each system's {@code install}. */
    public <M extends MechanicsModule> void register(M module) {
        MechanicsModule previous = modules.putIfAbsent(module.getClass(), module);
        if (previous != null) throw new IllegalStateException(
                module.getClass().getSimpleName() + " is already installed - install once, or unregister(...) first to swap configs");
    }

    /** Tears down an installed system (its node comes off the tree) so a fresh install may run. */
    public void unregister(Class<? extends MechanicsModule> type) {
        MechanicsModule previous = modules.remove(type);
        if (previous == null) return;
        if (previous instanceof ScopedSystem<?> system) profiles.dropValidator(system.key());
        previous.uninstall();
        if (previous.node() != null) uninstall(previous.node());
    }

    /** {@link #unregister} for every installed system (full teardown; the test harness resets per class). */
    public void unregisterAll() {
        for (Class<? extends MechanicsModule> type : List.copyOf(modules.keySet())) unregister(type);
    }

    public <M extends MechanicsModule> @Nullable M module(Class<M> type) {
        return type.cast(modules.get(type));
    }

    /** {@link #register} plus the node mount in one step; every system's {@code install} routes here. */
    public <M extends MechanicsModule> M installModule(M module) {
        register(module);
        if (module.node() != null) install(module.node());
        return module;
    }

    public @Nullable SprintTracker sprintTracker() { return sprintTracker; }
    public @Nullable MotionTracker motionTracker() { return motionTracker; }
    /** Who hit whom lately: {@code combat().of(player).killer()}. */
    public @NotNull CombatTracker combat() { return combat; }

    /** Installs with the current options; a failed init resets the flag instead of latching a partial installation. */
    public synchronized void init() {
        if (initialized) return;
        initialized = true; // inside the lock; the internal mounts assert it
        try {
            doInit();
        } catch (RuntimeException | Error e) {
            // the mounts already made would otherwise double on the retry this flag invites
            for (EventNode<? extends Event> child : List.copyOf(root.getChildren())) root.removeChild(child);
            initialized = false;
            throw e;
        }
    }

    /**
     * {@link #init}, {@code preset} as the global profile with its compat layer and a legacy preset's client fixes, then
     * every system. A system already installed is kept, one in {@code without} is left out. Register other block
     * placement rules first: the block systems wrap what is there.
     */
    @SafeVarargs
    public final void start(@NotNull Preset preset, Class<? extends MechanicsModule>... without) {
        init();
        MechanicsProfile.Builder profile = preset.profile().toBuilder().set(MechanicsKeys.COMPAT, preset.compat());
        if (preset.era() == ModContext.Era.LEGACY_18 && profile.get(MechanicsKeys.FIXES) == null) {
            profile.set(MechanicsKeys.FIXES, FixesLegacy.config());
        }
        profiles.setGlobal(profile.build());
        installAll(without);
    }

    /** Every system not yet installed but those in {@code without}, reading whatever profiles are set, now or later. */
    @SafeVarargs
    public final void installAll(Class<? extends MechanicsModule>... without) {
        Set<Class<? extends MechanicsModule>> skip = Set.of(without);
        SYSTEMS.forEach((type, install) -> {
            if (!skip.contains(type) && module(type) == null) install.accept(this);
        });
    }

    // ordered: BlocksSystem wraps the placement rules there are, FluidSystem then chains onto its
    private static final Map<Class<? extends MechanicsModule>, Consumer<Polyp>> SYSTEMS = new LinkedHashMap<>();
    static {
        SYSTEMS.put(BlocksSystem.class, BlocksSystem::install);
        SYSTEMS.put(ContainerSystem.class, ContainerSystem::install);
        SYSTEMS.put(AttackSystem.class, AttackSystem::install);
        SYSTEMS.put(DamageSystem.class, DamageSystem::install);
        SYSTEMS.put(KnockbackSystem.class, KnockbackSystem::install);
        SYSTEMS.put(ProjectileSystem.class, ProjectileSystem::install);
        SYSTEMS.put(MobsSystem.class, MobsSystem::install);
        SYSTEMS.put(FluidSystem.class, FluidSystem::install);
        SYSTEMS.put(AttributeSystem.class, AttributeSystem::install);
        SYSTEMS.put(CooldownSystem.class, CooldownSystem::install);
        SYSTEMS.put(ConsumableSystem.class, ConsumableSystem::install);
        SYSTEMS.put(BlockingSystem.class, BlockingSystem::install);
        SYSTEMS.put(HungerSystem.class, HungerSystem::install);
        SYSTEMS.put(DurabilitySystem.class, DurabilitySystem::install);
        SYSTEMS.put(FixesSystem.class, FixesSystem::install);
        SYSTEMS.put(Vri.class, Vri::install);
        SYSTEMS.put(ExplosionSystem.class, ExplosionSystem::install);
    }

    private void doInit() {
        // first: every install below may read it, and a null window nobody can reach is still a guard in six places
        clientInfo = new ClientInfoTracker(viaConnectionDetails);
        clientMods = new ClientMods(clientInfo);
        TickSystem.start();

        if (metaFix && !installPlayerProvider) {
            LOG.warn("metaFix is enabled but installPlayerProvider is not - the meta fix needs the PolypPlayer"
                    + " provider and will be inert (keep the provider on and set playerFactory instead).");
        }
        if (metaFix) MetaFix.installListeners();
        CompatMovement.install(this); // plain server API: covers foreign-provider players, so not provider-gated
        if (installPlayerProvider) {
            // reads the field per-connect, not bound at init: a factory set late still takes effect
            MinecraftServer.getConnectionManager().setPlayerProvider((conn, profile) -> playerFactory.apply(conn, profile));
            PlayerConfigApplier.install(this);
            InventorySync.install(this);
            TickPing.install(this); // inert unless PlayerConfig.tickPing
            InputOrder.install(this); // inert unless PlayerConfig.inputOrder
            // inert unless CompatConfig.disableOffhand
            CompatOffhand.install(this);
            // inert unless CompatConfig.blockPlaceReach
            CompatPlacement.install(this);
            // strips attack_range off creative-echoed items, so the client-view stamp never becomes server state
            CompatCreativeGuard.install(this);
            // 1.8 middle-click: a block already in the hotbar switches to it instead of overwriting the held slot
            CompatPickBlock.install(this);
            // inert unless CompatConfig.suppressSwim / suppressSprint
            CompatSprint.install(this);
        }
        // the one lib scoreboard team; features enroll, this cleans up on disconnect
        SharedTeam.install(this);
        SpectatorMode.install(this);
        Gliding.install(this);
        Experience.install(this);
        EffectParticles.install(this); // the swirl other players see: vanilla mirrors effects into the metadata
        // inert unless AttackConfig.fakeHits or CompatConfig.fistRayHits
        FakeHits.install(this);
        SwingStrikes.install(this); // inert unless AttackConfig.swingStrikes
        if (installWorldSounds) WorldSounds.install(this);
        if (guardCraftingGrid) CraftingGrid.install(this);
        profiles.onChange(changed -> {
            if (changed != null) {
                if (installPlayerProvider) PlayerConfigApplier.apply(this, changed);
                return;
            }
            refreshGlobalScaling();
            FixesSystem fixes = module(FixesSystem.class);
            if (fixes != null) fixes.profileChanged();
            if (installPlayerProvider) PlayerConfigApplier.applyAll(this);
        });
        refreshGlobalScaling();
        // per-subject scope: one world can run dilated (simulated TPS) while the rest doesn't
        TickScaler.resolver(subject -> profiles.resolve(subject, MechanicsKeys.TICK_SCALING));

        MinecraftServer.getGlobalEventHandler().addChild(root);
        root.addChild(apiEvents);

        trackersNode = EventNode.all("polyp:trackers");
        root.addChild(trackersNode);

        if (installSprintTracker) mountTracker(sprintTracker = new SprintTracker());
        if (installMotionTracker) mountTracker(motionTracker = new MotionTracker(profiles));
        mountTracker(combat = new CombatTracker(profiles));
        if (installAttackStrengthTracker) mountTracker(new AttackStrengthTracker());
        // the client-info hub also routes mod handshakes
        if (viaConnectionDetails || installPlayerProvider) mountTracker(clientInfo);
        if (installPlayerProvider) {
            clientMods.demand(p -> p instanceof PolypPlayer op ? op.compat().wantedCapabilities() : Set.of());
            clientMods.order(p -> p instanceof PolypPlayer op ? op.compat().modOrder() : Map.of());
            clientMods.values(p -> p instanceof PolypPlayer op ? op.compat().modValues() : Map.of());
            clientMods.choices(p -> p instanceof PolypPlayer op ? op.compat().modChoices() : Map.of());
            clientMods.required((p, c) -> p instanceof PolypPlayer op && op.compat().requires(c));
            clientMods.debug(p -> p instanceof PolypPlayer op && op.compat().modDebug());
            clientMods.context(p -> p instanceof PolypPlayer op ? op.compat().modContext() : null);
            clientMods.demand(p -> SpectatorHud.wanted(p)
                    ? Set.of(Capability.HUD_BARS_OFF) : Set.of());
            clientMods.demand(p -> services().projectiles() != null && services().projectiles().legacyHook(p)
                    ? Set.of(Capability.LEGACY_HOOK_PHYSICS) : Set.of());
            clientMods.demand(p -> p instanceof PolypPlayer op && !op.inventorySync().armorSwap()
                    ? Set.of(Capability.ARMOR_SWAP_OFF) : Set.of());
            clientMods.demand(p -> services().fluids() != null && p.getInstance() != null && !services().fluids().waterlogging(p)
                    ? Set.of(Capability.WATERLOGGING_OFF) : Set.of());
            clientMods.demand(p -> {
                BlocksSystem blocks = module(BlocksSystem.class);
                return blocks != null && p.getInstance() != null ? blocks.predictions(MechanicsWorld.viewed(p)) : Set.of();
            });
            // custom BLOCK_PLACE handlers must reach the placer by ClientFact.SERVER_PLACE_SOUND too
            clientMods.demand(p -> installWorldSounds && p instanceof PolypPlayer op && op.compat().serverPlaceSound() && WorldSounds.placeSounds(this, p)
                    ? Set.of(Capability.SERVER_PLACE_SOUND) : Set.of());
            clientModAdapters.forEach(clientMods::register);
            if (installViaBridge) ViaBridgeRpc.install(this);
            LegacyVelocityBridge.install(this); // mod shorts need no proxy; the 1.8 route checks the bridge
        }
    }

    /** Starts a tracker and mounts it under {@code polyp:trackers}. */
    public void mountTracker(Tracker tracker) {
        ensureInitialized();
        tracker.start();
        trackersNode.addChild(tracker.node());
    }

    public Services services() {
        ensureInitialized();
        return new Services(this);
    }

    /** Never null once {@link #init} has run - it is the first thing built. */
    public @NotNull ClientInfoTracker clientInfo() {
        ensureInitialized();
        return clientInfo;
    }

    /** Never null once {@link #init} has run. */
    public @NotNull ClientMods clientMods() {
        ensureInitialized();
        return clientMods;
    }

    /**
     * A per-player view of client-side info: protocol version, client mods, and a typed store keyed by
     * {@code ClientKey} for custom data. A fresh lightweight view each call.
     */
    public ClientProfile client(@NotNull Player player) {
        ensureInitialized();
        return clientInfo.of(player);
    }

    /** Scoped config profiles; assignable before {@link #init()} and swappable at runtime. */
    public MechanicsProfiles profiles() { return profiles; }

    private void refreshGlobalScaling() {
        TickScaler.setGlobal(profiles.resolve(null, MechanicsKeys.TICK_SCALING));
    }

    /**
     * Convenience node for Polyp API event listeners. API events dispatch through the global handler, so
     * listening here or on {@code MinecraftServer.getGlobalEventHandler()} both work.
     */
    public EventNode<@NotNull Event> events() {
        ensureInitialized();
        return apiEvents;
    }

    /** Installs a node under the root Polyp node. */
    public void install(EventNode<? extends @NotNull Event> node) {
        ensureInitialized();
        root.addChild(node);
    }

    public void uninstall(EventNode<? extends @NotNull Event> node) {
        root.removeChild(node);
    }

    private void ensureInitialized() {
        if (!initialized) throw new IllegalStateException("Polyp has not been initialized");
    }

    public boolean isInitialized() {
        return initialized;
    }
}
