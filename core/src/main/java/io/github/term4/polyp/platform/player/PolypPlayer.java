package io.github.term4.polyp.platform.player;

import org.jetbrains.annotations.ApiStatus;
import net.minestom.server.network.packet.server.play.DestroyEntitiesPacket;
import net.minestom.server.network.packet.client.play.ClientPlayerActionPacket;
import io.github.term4.polyp.tracking.SprintTracker;
import net.minestom.server.network.packet.server.play.RespawnPacket;
import net.minestom.server.network.packet.server.play.JoinGamePacket;
import io.github.term4.polyp.platform.compatibility.SpectatorHud;
import io.github.term4.polyp.MechanicsKeys;
import io.github.term4.polyp.Polyp;
import io.github.term4.polyp.tracking.ClientVersion;
import io.github.term4.polyp.mechanics.knockback.KnockbackConfig;
import io.github.term4.polyp.mechanics.projectile.ProjectileConfig;
import io.github.term4.polyp.platform.compatibility.CompatConfig;
import io.github.term4.polyp.platform.compatibility.LegacyMotion;
import io.github.term4.polyp.platform.compatibility.CompatState;
import io.github.term4.polyp.platform.fixes.RefreshPositionFix;
import io.github.term4.polyp.platform.inventory.InventorySync;
import io.github.term4.polyp.platform.fixes.client.LegacyInventorySlotFix;
import io.github.term4.polyp.platform.fixes.client.LegacyHealthRoundingFix;
import io.github.term4.polyp.platform.fixes.client.LegacyPlacementHalfFix;
import io.github.term4.polyp.platform.fixes.client.LegacyTabGridFix;
import io.github.term4.polyp.mechanics.damage.silent.HurtSuppression;
import io.github.term4.polyp.platform.fixes.client.UseItemInterruptFix;
import io.github.term4.polyp.platform.fixes.client.EquipmentSlotsFix;
import io.github.term4.polyp.platform.fixes.client.SelfMetaFilter;
import io.github.term4.polyp.util.tick.TickScaler;
import io.github.term4.polyp.util.tick.TickSystem;
import io.github.term4.polyp.world.ExternallyTickable;
import io.github.term4.polyp.world.MechanicsWorld;
import io.github.term4.polyp.platform.fixes.EffectResyncFix;
import io.github.term4.polyp.platform.fixes.FixToggleConfig;
import io.github.term4.polyp.platform.fixes.FixesConfig;
import io.github.term4.polyp.platform.fixes.FixesSystem;
import net.minestom.server.collision.BoundingBox;
import net.minestom.server.coordinate.Pos;
import net.minestom.server.entity.EntityPose;
import net.minestom.server.entity.Metadata;
import net.minestom.server.entity.Player;
import net.minestom.server.instance.Chunk;
import net.minestom.server.network.packet.client.ClientPacket;
import net.minestom.server.network.packet.client.common.ClientPongPacket;
import net.minestom.server.network.packet.server.SendablePacket;
import net.minestom.server.network.packet.server.ServerPacket;
import net.minestom.server.network.packet.server.play.EntityHeadLookPacket;
import net.minestom.server.network.packet.server.play.EntityPositionAndRotationPacket;
import net.minestom.server.network.packet.server.play.EntityPositionPacket;
import net.minestom.server.network.packet.server.play.EntityRotationPacket;
import net.minestom.server.network.packet.server.play.SpawnEntityPacket;
import net.minestom.server.utils.PacketViewableUtils;
import net.minestom.server.network.packet.server.play.EntityStatusPacket;
import net.minestom.server.entity.EntityStatuses;
import net.minestom.server.entity.PlayerHand;
import net.minestom.server.network.packet.client.play.ClientPunchPacket;
import net.minestom.server.item.Material;
import net.minestom.server.network.packet.client.play.ClientPlayerBlockPlacementPacket;
import net.minestom.server.network.packet.client.play.ClientUseItemPacket;
import io.github.term4.polyp.mechanics.fluids.FluidSystem;
import io.github.term4.polyp.mechanics.fluids.FluidsConfig;
import io.github.term4.polyp.util.BodyAttributes;
import net.minestom.server.entity.Entity;
import net.minestom.server.entity.EquipmentSlot;
import net.minestom.server.network.packet.server.play.EntityEquipmentPacket;
import net.minestom.server.network.packet.server.play.EntityAttributesPacket;
import net.minestom.server.network.packet.server.play.EntityVelocityPacket;
import net.minestom.server.network.packet.server.play.EntityMetaDataPacket;
import net.kyori.adventure.key.Key;
import net.minestom.server.entity.attribute.AttributeModifier;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.concurrent.ArrayBlockingQueue;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.minestom.server.MinecraftServer;
import net.minestom.server.component.DataComponents;
import net.minestom.server.item.ItemStack;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import net.minestom.server.network.packet.server.play.UpdateHealthPacket;
import net.minestom.server.network.player.GameProfile;
import net.minestom.server.network.player.PlayerConnection;
import net.minestom.server.potion.PotionEffect;
import net.minestom.server.potion.TimedPotion;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.time.Duration;
import java.util.function.BooleanSupplier;
import java.util.concurrent.TimeUnit;
import net.minestom.server.property.ServerProperties;
import net.minestom.server.event.player.PlayerHandAnimationEvent;
import net.minestom.server.item.component.SwingAnimation;
import net.minestom.server.utils.time.Cooldown;
import java.util.Map;
import java.util.Objects;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Predicate;

/**
 * The library's custom {@link Player}: self-echo suppression ({@link SelfMetaFilter}), a position-broadcast
 * throttle, the self-placement exclusion, and the cross-version compat overrides (pose/hitbox/eye/attack-box,
 * state in {@link CompatState}). Each behavior is opt-in and wired by {@code Polyp}.
 */
public class PolypPlayer extends Player implements ExternallyTickable {

    private static final long FIRST_KEEP_ALIVE_MS = 2_000;

    private @Nullable SelfMetaFilter selfMetaFilter = SelfMetaFilter.defaultPlayerFilter();
    private boolean processingClientInput = false;
    private final Map<Integer, Byte> sentFlags = new HashMap<>();
    private boolean velocityToSelfOnly;
    private final HitHold hitHold = new HitHold(this);
    private final Outbox outbox = new Outbox(this);
    private final TickPing tickPing = new TickPing(this);
    private volatile long lastHeard; // nanoTime of the last packet's arrival
    private static final Key SPRINTING = Key.key("sprinting"); // LivingEntity's, private there
    /** What this client holds per attribute, keyed by the attribute's key. */
    private final Map<Key, EntityAttributesPacket.Property> attributesKnown = new ConcurrentHashMap<>();
    private int positionBroadcastInterval = 1;
    private PlayerConfig.@Nullable PositionRelay positionRelay;
    private final long serverSyncTicks = getSynchronizationTicks();
    // EntityTrackerEntry's memory beside lastSyncedPosition: on-ground at the last absolute send, head, metadata
    private boolean relayedGround;
    private float relayedHead;
    private int relayedMeta;
    private boolean impulse;
    private long trackedTick = -1;
    private boolean selfPlacing = false;
    // vanilla's swing gate (EntityLivingBase.swingItem, LivingEntity.swing): the arm restarts only once half done,
    // so a relay at most every four ticks, plus a second click inside the same tick
    private boolean swinging;
    private boolean punching;
    private boolean stabbing;
    private int swingTick;
    private final CompatState compat = new CompatState();
    private final UseItemAimSync aimSync = new UseItemAimSync();
    private final AttackAimSync attackSync = new AttackAimSync();
    // addPacketToQueue runs on the read thread for every inbound packet: the gates and the tail are built once
    private final BooleanSupplier placementHalfGate = () -> compat.legacyClient() && fixEnabled(FixesConfig::legacyPlacementHalf);
    private final BooleanSupplier attackSyncGate = this::attackAimSyncEnabled;
    private final Predicate<ClientPacket> aimSyncGate = this::useItemAimSyncEnabled;
    private final Consumer<ClientPacket> queueTail = this::enqueue;
    private final Consumer<ClientPacket> aimSyncStage = p -> aimSync.intercept(p, aimSyncGate, queueTail);
    private final InventorySync inventorySync = new InventorySync(this);
    private final BooleanSupplier healthRounding =
            () -> compat.legacyClient() && fixEnabled(FixesConfig::legacyHealthRounding);

    public PolypPlayer(PlayerConnection connection, GameProfile gameProfile) {
        super(connection, gameProfile);
        // a client punch relays straight from the event, never through swingHand
        if (eventNode() != null) eventNode().addListener(PlayerHandAnimationEvent.class, e -> {
            if (doubledUseSwing(e.getHand()) || unwantedUseSwing() || !swingAccepted()) e.setCancelled(true);
        });
        // vanilla scans item pickups every tick; Minestom's default 5-tick cooldown adds up to 250ms of pickup lag
        this.itemPickupCooldown = new Cooldown(Duration.ZERO);
        // Minestom's 10-tick orb gate; the experience config holds vanilla's 2
        this.experiencePickupCooldown = new Cooldown(Duration.ZERO);
        // slot refreshes must reach sendPacket bare or the per-client item rewrite skips them (see PerViewerInventory)
        this.inventory = new PerViewerInventory();
        // Minestom keep-alives on the tick a player joins; a 1.7 client that gets one inside the tick it switches to
        // play still holds the login handler (KeepAlive is netty-thread priority there) and dies with a
        // ClassCastException. Vanilla 1.8's first keep-alive comes 2s after join.
        refreshKeepAlive(System.nanoTime() - TimeUnit.MILLISECONDS.toNanos(ServerProperties.KEEP_ALIVE_DELAY.get() - FIRST_KEEP_ALIVE_MS));
        refreshAnswerKeepAlive(true);
    }

    // @ApiStatus.Internal override: super is exactly this field write + dispatcher().updateElement (verified
    // 2026.08.28-26.2, re-verify on bumps) - an externally ticked player in the global dispatcher double-ticks
    @Override protected void refreshCurrentChunk(@NotNull Chunk chunk) {
        if (MechanicsWorld.externallyTicked(this)) {
            currentChunk = chunk;
            return;
        }
        super.refreshCurrentChunk(chunk);
    }

    // Minestom's own queue is private: held here so a tick's batch can be ranked (InputOrder)
    private final ArrayBlockingQueue<ClientPacket> inbox = new ArrayBlockingQueue<>(ServerProperties.PLAYER_PACKET_QUEUE_SIZE.get());
    private volatile @Nullable InputOrder inputOrder;
    private boolean updating;
    private final Object drainLock = new Object();
    private int drainedEarly;
    private long drainedTick = -1;
    private long drainedServerTick = -1;

    /** Null = arrival order in the update. A shard on its own clock always drains first; only the rank applies there. */
    @ApiStatus.Internal
    public @Nullable InputOrder inputOrder() {
        return inputOrder;
    }

    @ApiStatus.Internal
    public void inputOrder(@Nullable InputOrder order) {
        inputOrder = order;
    }

    private void enqueue(ClientPacket packet) {
        if (!inbox.offer(packet)) {
            kick(Component.text("Too Many Packets", NamedTextColor.RED));
            return;
        }
        InputOrder order = inputOrder;
        if (order != null && order.drainsOnArrival(packet)) MechanicsWorld.runBetweenTicks(this, this::drainOnArrival);
    }

    private void drainOnArrival() {
        if (getInstance() == null || isRemoved()) return;
        drain(true);
    }

    @Override public void update(long time) {
        updating = true;
        try {
            super.update(time);
        } finally {
            updating = false;
        }
    }

    // one drain per tick of whichever clock owns the player; a second pass would double the per-tick cap
    @Override public void interpretPacketQueue() {
        if (getInstance() != null) {
            long tick = MechanicsWorld.externalTick(this);
            if (tick >= 0) {
                if (tick == drainedTick) return;
                drainedTick = tick;
                outbox.tickStarted();
            } else if (updating && drainedServerTick == InputOrder.serverTick()) {
                return;
            }
        }
        drainInbox();
    }

    void drainAtTickStart() {
        drainedServerTick = InputOrder.serverTick();
        drainInbox();
    }

    private void drainInbox() {
        drain(false);
    }

    // early drains share the tick's packet cap, so attack spam can't multiply it
    private void drain(boolean early) {
        synchronized (drainLock) {
            int cap = ServerProperties.PLAYER_PACKET_PER_TICK.get() - drainedEarly;
            if (!early) drainedEarly = 0;
            if (cap <= 0 || inbox.isEmpty()) return;
            List<ClientPacket> batch = new ArrayList<>(Math.min(inbox.size(), cap));
            inbox.drainTo(batch, cap);
            if (early) drainedEarly += batch.size();
            process(batch);
        }
    }

    private static final ThreadLocal<Boolean> HANDLING = ThreadLocal.withInitial(() -> Boolean.FALSE);

    /** Whether this thread is handling a client packet: vanilla's packet phase, ahead of the tick's tracker pass. */
    @ApiStatus.Internal
    public static boolean handlingInput() {
        return HANDLING.get();
    }

    private void process(List<ClientPacket> batch) {
        HANDLING.set(Boolean.TRUE);
        try {
            processBatch(batch);
        } finally {
            HANDLING.set(Boolean.FALSE);
        }
    }

    private void processBatch(List<ClientPacket> batch) {
        InputOrder order = inputOrder;
        var rank = order != null ? order.rank() : null;
        if (rank != null) batch.sort(Comparator.comparingInt(rank)); // stable: arrival order within a rank
        var manager = MinecraftServer.getPacketListenerManager();
        for (ClientPacket packet : batch) {
            punching = packet instanceof ClientPunchPacket;
            stabbing = packet instanceof ClientPlayerActionPacket action && action.status() == ClientPlayerActionPacket.Status.STAB;
            try {
                manager.processClientPacket(packet, getPlayerConnection());
            } catch (Throwable e) {
                MinecraftServer.getExceptionManager().handleException(e);
            } finally {
                punching = false;
                stabbing = false;
            }
        }
    }

    private volatile @Nullable Integer latencyInterval;
    private volatile int measuredLatency;

    @Nullable Integer latencyInterval() { return latencyInterval; }
    void latencyInterval(@Nullable Integer ticks) { this.latencyInterval = ticks; }

    @Override
    public int getLatency() { return measuredLatency; }

    @Override
    public void refreshLatency(int latency) {
        this.measuredLatency = latency;
        if (latencyInterval == null) super.refreshLatency(latency);
        else LatencyBatch.add(this);
    }

    private volatile boolean relayWear = true;

    void relayWear(boolean relay) {
        relayWear = relay;
    }

    private volatile boolean relayVelocity;

    void relayVelocity(boolean relay) {
        relayVelocity = relay;
    }

    @Override
    public void syncEquipment(@NotNull EquipmentSlot slot, @NotNull ItemStack stack) {
        // called before the slot is written
        if (!relayWear && onlyWearDiffers(getEquipment(slot), stack)) return;
        super.syncEquipment(slot, stack);
    }

    private static boolean onlyWearDiffers(ItemStack before, ItemStack after) {
        Integer wear = after.get(DataComponents.DAMAGE);
        return !before.isAir() && wear != null && !wear.equals(before.get(DataComponents.DAMAGE))
                && before.with(DataComponents.DAMAGE, wear).equals(after);
    }

    private volatile boolean maskHealth;
    private boolean showingToViewer;

    void maskHealth(boolean mask) {
        if (maskHealth == mask) return;
        maskHealth = mask;
        sendPacketToViewers(super.getMetadataPacket()); // what they hold is from the other mode
    }

    @Override
    public EntityMetaDataPacket getMetadataPacket() {
        EntityMetaDataPacket packet = super.getMetadataPacket();
        return maskHealth && showingToViewer ? HealthMask.apply(packet) : packet;
    }

    @Override
    public void updateNewViewer(@NotNull Player player) {
        showingToViewer = true;
        try {
            super.updateNewViewer(player);
        } finally {
            showingToViewer = false;
        }
    }

    @Override public void tick(long time) {
        if (!MechanicsWorld.ownsCurrentTick(this)) return;
        super.tick(time);
        tickSwing();
        track();
    }

    @Override public void swingHand(PlayerHand hand, SwingAnimation animation) {
        if (swingAccepted()) super.swingHand(hand, animation);
    }

    // the server's own swing for a block use; a pre-26.3 client sends its own, which Via turns into a punch
    private boolean doubledUseSwing(PlayerHand hand) {
        if (punching || hand != PlayerHand.MAIN) return false;
        Polyp polyp = Polyp.getInstance();
        return polyp != null && polyp.isInitialized()
                && polyp.clientInfo().protocolOrAssumed(this) <= ClientVersion.OWN_USE_SWING_PROTOCOL_MAX;
    }

    private boolean unwantedUseSwing() {
        return !punching && !stabbing && compat.suppressUseSwing();
    }

    private boolean swingAccepted() {
        if (swinging && swingTick >= 0 && swingTick < swingDuration() / 2) return false;
        swingTick = -1;
        swinging = true;
        return true;
    }

    // after the tick's packets, as updateArmSwingProgress runs: a click reads the count the previous tick left
    private void tickSwing() {
        if (!swinging) {
            swingTick = 0;
            return;
        }
        if (++swingTick >= swingDuration()) {
            swingTick = 0;
            swinging = false;
        }
    }

    private int swingDuration() {
        TimedPotion haste = getEffect(PotionEffect.HASTE);
        if (haste != null) return 6 - (1 + haste.potion().amplifier());
        TimedPotion fatigue = getEffect(PotionEffect.MINING_FATIGUE);
        if (fatigue != null) return 6 + (1 + fatigue.potion().amplifier()) * 2;
        return 6;
    }

    /** Set by {@code MetaFix} around the client-input listeners; while {@code true}, self-bound echoes are filtered. */
    @ApiStatus.Internal
    public void setProcessingClientInput(boolean value) {
        this.processingClientInput = value;
    }

    /** The active self-metadata filter, or {@code null} when filtering is disabled. */
    public @Nullable SelfMetaFilter getSelfMetaFilter() {
        return selfMetaFilter;
    }

    public void setSelfMetaFilter(@Nullable SelfMetaFilter filter) {
        this.selfMetaFilter = filter;
    }

    /** Updates player state without sending the change to this player; viewers still receive it. */
    public void suppressSelf(@NotNull Runnable action) {
        processingClientInput = true;
        try {
            action.run();
        } finally {
            processingClientInput = false;
        }
    }

    HitHold hitHold() {
        return hitHold;
    }

    Outbox outbox() {
        return outbox;
    }

    /** How this player's packets wait, or {@code null}: they leave as they come. */
    public @Nullable PacketDelay packetDelay() {
        return outbox.stream();
    }

    public void packetDelay(@Nullable PacketDelay delay) {
        outbox.stream(delay);
    }

    /** Whether a viewer of {@code entity} has a {@link #packetDelay}: Minestom's batched relays would pass it by. */
    @ApiStatus.Internal
    public static boolean viewersDelayed(@NotNull Entity entity) {
        return Outbox.anyDelayed(entity.getViewers());
    }

    @Override
    public boolean hasPredictableViewers() {
        return super.hasPredictableViewers() && !viewersDelayed(this);
    }

    public TickPing tickPing() {
        return tickPing;
    }

    long lastHeard() {
        return lastHeard;
    }

    /** Runs {@code action} with this player's own velocity packets kept from its viewers. */
    @ApiStatus.Internal
    public void velocityToSelfOnly(@NotNull Runnable action) {
        velocityToSelfOnly = true;
        try {
            action.run();
        } finally {
            velocityToSelfOnly = false;
        }
    }

    // the flag bytes as last sent, so the self filter can tell a server-owned bit's change from a predicted one's
    private Map<Integer, Byte> trackFlags(Map<Integer, Metadata.Entry<?>> entries) {
        Map<Integer, Byte> before = new HashMap<>(2);
        synchronized (sentFlags) {
            for (var e : entries.entrySet()) {
                if (!(e.getValue().value() instanceof Byte flags)) continue;
                // unseen = the client's default
                Byte prev = sentFlags.put(e.getKey(), flags);
                before.put(e.getKey(), prev != null ? prev : 0);
            }
        }
        return before;
    }

    @Override
    public void sendPacketToViewersAndSelf(@NotNull SendablePacket packet) {
        if ((velocityToSelfOnly || !relayVelocity && !isFlyingWithElytra()) && packet instanceof EntityVelocityPacket velocity && velocity.entityId() == getEntityId()) {
            sendPacket(packet);
            return;
        }
        // vanilla 1.8 sends status 9 to the eater alone; Minestom sends it to the viewers too, whose clients then
        // predict the vanilla remainder (a potion's glass bottle) over the hand they were sent inside the finish.
        // The hand goes out again behind it, so the prediction never outlives the tick
        if (packet instanceof EntityStatusPacket(int id, byte status) && id == getEntityId()
                && status == EntityStatuses.Player.MARK_ITEM_FINISHED) {
            super.sendPacketToViewersAndSelf(packet);
            PlayerHand hand = getItemUseHand() == PlayerHand.OFF ? PlayerHand.OFF : PlayerHand.MAIN;
            EquipmentSlot slot = hand == PlayerHand.OFF ? EquipmentSlot.OFF_HAND : EquipmentSlot.MAIN_HAND;
            EntityEquipmentPacket held = new EntityEquipmentPacket(getEntityId(), Map.of(slot, getItemInHand(hand)));
            for (Player viewer : getViewers()) viewer.sendPacket(held); // bare: each viewer's own item view applies
            return;
        }
        Map<Integer, Byte> flagsBefore = packet instanceof EntityMetaDataPacket(int id, Map<Integer, Metadata.Entry<?>> changed)
                && id == getEntityId() ? trackFlags(changed) : Map.of();
        if (processingClientInput && selfMetaFilter != null) {
            // client-predicted metadata (crouch, use item, elytra): viewers get the full packet, self only the rest
            if (packet instanceof EntityMetaDataPacket(int entityId, Map<Integer, Metadata.Entry<?>> entries) && entityId == getEntityId()) {
                Map<Integer, Metadata.Entry<?>> filtered = selfMetaFilter.filter(entries, flagsBefore);
                if (filtered != null) {
                    if (!filtered.isEmpty()) {
                        sendPacket(new EntityMetaDataPacket(entityId, filtered));
                    }
                    sendPacketToViewers(packet);
                    return;
                }
            }
            if (packet instanceof EntityAttributesPacket attr
                    && attr.entityId() == getEntityId()
                    && selfMetaFilter.suppressAttributes()
                    && sprintEcho(attr)) {
                remember(attr);
                sendPacketToViewers(packet);
                return;
            }
        }
        super.sendPacketToViewersAndSelf(packet);
    }

    // a change to nothing but the sprint modifier: the client applied that one itself. Anything else (a potion's
    // speed push under a use-item packet) is the server's to send, or the client never slows down
    private boolean sprintEcho(EntityAttributesPacket packet) {
        for (EntityAttributesPacket.Property property : packet.properties()) {
            EntityAttributesPacket.Property known = attributesKnown.get(property.attribute().key());
            // never sent: the client holds this type's default (a player's speed is 0.1, the registry's 0.7), which is
            // also what a lazily created instance first sends
            double knownValue = known != null ? known.value()
                    : getEntityType().defaultAttributes().getOrDefault(property.attribute(), property.attribute().defaultValue());
            List<AttributeModifier> knownModifiers = known != null ? known.modifiers() : List.of();
            if (knownValue != property.value() || !butSprint(knownModifiers).equals(butSprint(property.modifiers()))) return false;
        }
        return true;
    }

    private static Set<AttributeModifier> butSprint(List<AttributeModifier> modifiers) {
        Set<AttributeModifier> out = new HashSet<>(modifiers);
        out.removeIf(modifier -> modifier.id().equals(SPRINTING));
        return out;
    }

    private void remember(EntityAttributesPacket packet) {
        for (EntityAttributesPacket.Property property : packet.properties()) {
            attributesKnown.put(property.attribute().key(), property);
        }
    }

    @ApiStatus.Internal
    public @NotNull InventorySync inventorySync() { return inventorySync; }

    @Override
    public void sendPacket(@NotNull SendablePacket packet) {
        // a silent hit swallows its own health echo here rather than from PlayerPacketOutEvent: one listener on
        // that event costs the server an extract, an allocation and a dispatch for EVERY outgoing packet
        if (HurtSuppression.swallows(this, packet)) return;
        // Minestom's setSkin destroys the player on their own client: ViaRewind then drops their own metadata until a world change
        if (packet instanceof DestroyEntitiesPacket(List<Integer> gone) && gone.equals(List.of(getEntityId()))) return;
        if (packet instanceof EntityAttributesPacket attr && attr.entityId() == getEntityId()) remember(attr);
        // holds the client's food gate shut against ANY server re-send (eat, regen, exhaustion) while the gate is held
        if (compat.sprintGate() == CompatConfig.SprintGate.FOOD
                && packet instanceof UpdateHealthPacket uh && uh.food() > 6) {
            packet = new UpdateHealthPacket(uh.health(), 6, uh.foodSaturation());
        }
        // a respawn takes the client's window with it, and a 1.8 client never says so
        if (packet instanceof RespawnPacket && getOpenInventory() != null) closeInventory();
        // server items: the sync records what the client is sent before the per-client view rewrites it
        SendablePacket synced = inventorySync.outgoing(packet);
        if (synced == null) return;
        SendablePacket p = LegacyInventorySlotFix.rewrite(compat.legacyClient(),
                EquipmentSlotsFix.rewrite(compat.rewriteItems(synced)));
        p = SpectatorHud.rewrite(this, p);
        p = ViewRewrites.apply(this, p);
        p = LegacyHealthRoundingFix.rewrite(this, healthRounding, p);
        // not gated on the client: join lands before the protocol is known, and 1.8+ ignores the field
        if (p instanceof JoinGamePacket) p = LegacyTabGridFix.rewrite(p, tabSlots());
        UseItemInterruptFix.onOutgoing(this, p); // a slot rewrite under the using hand ends the use, as vanilla does
        if (!HitHold.capture(this, p)) super.sendPacket(LegacyMotion.swap(this, p));
        SendablePacket exact = LegacyMotion.afterSpawn(this, p);
        if (exact != null && !HitHold.capture(this, exact)) super.sendPacket(exact);
        EffectResyncFix.afterSpawn(this, p); // a spawn owes this viewer the effects that entity already carries
        // a respawn or join carries the real game mode; the spoof follows it
        if ((p instanceof RespawnPacket || p instanceof JoinGamePacket) && SpectatorHud.hidden(this)) {
            SendablePacket spoof = SpectatorHud.spoof(this);
            if (!HitHold.capture(this, spoof)) super.sendPacket(spoof);
        }
        // the client's player entity is recreated here, not sprinting and never saying so: a stale flag lands a w-tap
        if (p instanceof RespawnPacket) {
            SprintTracker.clearTransient(this);
            if (isSprinting()) setSprinting(false);
        }
    }

    @Override
    public void sendPackets(@NotNull SendablePacket... packets) {
        outbox.release();
        super.sendPackets(packets);
    }

    @Override
    public void sendPackets(@NotNull Collection<? extends SendablePacket> packets) {
        outbox.release();
        super.sendPackets(packets);
    }

    // a skin refresh writes the new body to the viewer's connection: past their waiting tab entry, it is never drawn
    @Override
    protected void showPlayer(@NotNull PlayerConnection connection) {
        if (connection.getPlayer() instanceof PolypPlayer viewer) viewer.outbox.release();
        boolean nested = showingToViewer;
        showingToViewer = true;
        try {
            super.showPlayer(connection);
        } finally {
            showingToViewer = nested;
        }
    }

    // bulk equipment resends (respawn/teleport) group into a CachedPacket the per-viewer transform can't unwrap,
    // so strip empty slots before grouping - else BODY=AIR reaches ViaBackwards and hides the chestplate
    @Override
    public void sendPacketToViewers(@NotNull SendablePacket packet) {
        SendablePacket rewritten = EquipmentSlotsFix.rewrite(packet);
        if (maskHealth && rewritten instanceof EntityMetaDataPacket meta && meta.entityId() == getEntityId()) {
            rewritten = HealthMask.apply(meta);
        }
        // The blocking-pose stamp is per-VIEWER (a modern client poses the block off ITS copy of the held item), so
        // equipment must arrive bare for each viewer's own item view to apply - grouping would share one CachedPacket.
        if (rewritten instanceof EntityEquipmentPacket && anyViewerRewritesItems() || ViewRewrites.bare(rewritten)) {
            for (Player viewer : getViewers()) viewer.sendPacket(rewritten);
            return;
        }
        super.sendPacketToViewers(rewritten);
    }

    private boolean anyViewerRewritesItems() {
        for (Player viewer : getViewers()) {
            if (viewer instanceof PolypPlayer op && op.compat().rewritesItems()) return true;
        }
        return false;
    }

    /**
     * {@link Player#updatePose()} recomputes the pose every tick (crawl enter/exit), not only in packet listeners -
     * without arming the echo guard here the self-bound pose echo slips through (the crawl/stand stutter).
     * A direct {@code setPose} doesn't route here, so server-authoritative poses still echo.
     */
    @Override
    protected void updatePose() {
        boolean previous = processingClientInput;
        processingClientInput = true;
        compat.resetInterceptedPose(); // setPose (via super.updatePose) re-captures any disabled pose computed this tick
        try {
            super.updatePose();
        } finally {
            processingClientInput = previous;
        }
    }

    /**
     * A compat-disabled pose is rewritten to {@code STANDING} before it reaches metadata (1.8 parity). Sent with the
     * echo guard cleared so the correction reaches the mispredicting client; the metadata layer dedups the repeat.
     */
    @Override
    public void setPose(@NotNull EntityPose pose) {
        if (compat.isPoseDisabled(pose)) {
            compat.recordInterceptedPose(pose); // what the client believes it's in
            boolean previous = processingClientInput;
            processingClientInput = false;
            try {
                super.setPose(EntityPose.STANDING);
            } finally {
                processingClientInput = previous;
            }
            return;
        }
        super.setPose(pose);
    }

    /** This player's cross-version compat state + logic (pose/hitbox/eye/attack-box); pushed from {@code CompatConfig}. */
    public @NotNull CompatState compat() { return compat; }

    // legacyHitbox: the server box stays standing regardless of pose (1.8 parity; CompatMovement blocks the sneak gap)
    @Override
    public BoundingBox getBoundingBox() {
        return BodyAttributes.scaled(compat.legacyHitbox() ? boundingBox : super.getBoundingBox(), BodyAttributes.scale(this));
    }

    /** The SERVER-treated eye height (projectile spawn, drowning); what the client believes is {@code ClientEye}. */
    @Override
    public double getEyeHeight() {
        return compat.eyeHeight(super.getEyeHeight(), getPose()) * BodyAttributes.scale(this);
    }

    /** Position-broadcast cadence to viewers: 1 = every tick (Minestom), 2 = every other (Spigot). */
    @ApiStatus.Internal
    public void setPositionBroadcastInterval(int interval) {
        if (interval < 1) throw new IllegalArgumentException("interval must be >= 1");
        this.positionBroadcastInterval = interval;
    }

    @ApiStatus.Internal
    public int getPositionBroadcastInterval() {
        return positionBroadcastInterval;
    }

    /** The tracker's gates on what of this player's movement goes out; null relays every move at the interval. */
    @ApiStatus.Internal
    public void setPositionRelay(PlayerConfig.@Nullable PositionRelay relay) {
        if (Objects.equals(relay, positionRelay)) return;
        this.positionRelay = relay;
        setSynchronizationTicks(relay != null ? relay.fullSync() : serverSyncTicks);
        relayedGround = isOnGround();
        relayedHead = headRotation;
        relayedMeta = metadata();
    }

    @ApiStatus.Internal
    public PlayerConfig.@Nullable PositionRelay getPositionRelay() {
        return positionRelay;
    }

    /** Where viewers were last told this player is: what a client's relative moves build on. */
    public @NotNull Pos relayedPosition() {
        return lastSyncedPosition;
    }

    @Override
    public void refreshPosition(Pos newPosition, boolean ignoreView, boolean sendPackets) {
        // gated players relay from track(), once a tick
        boolean send = sendPackets && positionRelay == null && onBeat();
        super.refreshPosition(newPosition, ignoreView, send); // api-internal override
        Pos retry = RefreshPositionFix.swallowedRetry(this, newPosition);
        if (retry != null) super.refreshPosition(retry, ignoreView, send);
    }

    private boolean onBeat() {
        // identity at 20 TPS, throttled toward ~client Hz as server TPS rises
        int cadence = TickScaler.clientCadence(positionBroadcastInterval);
        return cadence <= 1 || getAliveTicks() % cadence == 0;
    }

    // EntityTrackerEntry.track, after the tick's packets: on the beat, or off it for an impulse or a metadata change
    private void track() {
        PlayerConfig.PositionRelay gates = positionRelay;
        if (gates == null) return;
        trackedTick = TickSystem.tick(this);
        int meta = metadata();
        boolean dirty = meta != relayedMeta;
        relayedMeta = meta;
        boolean forced = impulse || gates.impulse() && dirty;
        impulse = false;
        if (onBeat() || forced) relay(gates);
    }

    /** A knockback landed: the tracker looks at this body this tick, off the beat ({@code EntityLiving} sets isAirBorne). */
    @ApiStatus.Internal
    public void relayImpulse() {
        PlayerConfig.PositionRelay gates = positionRelay;
        if (gates == null || !gates.impulse()) return;
        if (trackedTick == TickSystem.tick(this)) relay(gates);
        else impulse = true;
    }

    private void relay(PlayerConfig.PositionRelay gates) {
        if (getInstance() == null || isRemoved()) return;
        Pos at = getPosition();
        Pos last = lastSyncedPosition;
        double dx = Math.abs(at.x() - last.x()), dy = Math.abs(at.y() - last.y()), dz = Math.abs(at.z() - last.z());
        // a relative move is a byte of 1/32s; an on-ground change goes out absolute too
        if (dx >= 4 || dy >= 4 || dz >= 4 || gates.groundSync() && isOnGround() != relayedGround) {
            synchronizePosition();
        } else {
            boolean moved = !at.samePoint(last) && (dx >= gates.move() || dy >= gates.move() || dz >= gates.move()
                    || gates.keepAlive() > 0 && getAliveTicks() % gates.keepAlive() == 0);
            boolean turned = !at.sameView(last)
                    && (turn(at.yaw(), last.yaw()) >= gates.turn() || Math.abs(at.pitch() - last.pitch()) >= gates.turn());
            ServerPacket packet = moved && turned ? EntityPositionAndRotationPacket.getPacket(getEntityId(), at, last, isOnGround())
                    : moved ? EntityPositionPacket.getPacket(getEntityId(), at, last, isOnGround())
                    : turned ? new EntityRotationPacket(getEntityId(), at.yaw(), at.pitch(), isOnGround()) : null;
            if (packet != null) {
                PacketViewableUtils.prepareViewablePacket(currentChunk, packet, this);
                lastSyncedPosition = (moved ? at : last).withView(turned ? at.yaw() : last.yaw(), turned ? at.pitch() : last.pitch());
            }
        }
        float head = headRotation;
        if (head != relayedHead && turn(head, relayedHead) >= gates.turn()) {
            PacketViewableUtils.prepareViewablePacket(currentChunk, new EntityHeadLookPacket(getEntityId(), head), this);
            relayedHead = head;
        }
    }

    private static float turn(float to, float from) {
        float d = (to - from) % 360f;
        return Math.abs(d > 180f ? d - 360f : d < -180f ? d + 360f : d);
    }

    // 1.8 PlayerConnection: leaving the ground going up calls EntityLiving.bF, which sets isAirBorne
    @Override
    public void refreshOnGround(boolean onGround) {
        boolean was = isOnGround();
        super.refreshOnGround(onGround);
        if (was && !onGround && getPosition().y() > getPreviousPosition().y()) relayImpulse();
    }

    // a late viewer starts where the others were last sent: the relative moves build on it
    @Override
    protected SpawnEntityPacket getSpawnPacket() {
        SpawnEntityPacket spawn = super.getSpawnPacket();
        return positionRelay == null ? spawn : new SpawnEntityPacket(spawn.entityId(), spawn.uuid(), spawn.type(),
                lastSyncedPosition, spawn.headRot(), spawn.data(), spawn.velocity());
    }

    // Player's teleport sync calls super.synchronizePosition() directly: a teleport skips this
    @Override
    protected void synchronizePosition() {
        super.synchronizePosition();
        relayedGround = isOnGround();
    }

    // the DataWatcher fields a fight dirties
    private int metadata() {
        return (isSprinting() ? 1 : 0) | (isSneaking() ? 2 : 0) | (isOnFire() ? 4 : 0) | (isInvisible() ? 8 : 0)
                | (isUsingItem() ? 16 : 0) | Float.floatToIntBits(getHealth()) << 5;
    }

    // aim sync (see UseItemAimSync / AttackAimSync); runs on the connection's read thread. Independent packet types
    // (a client can't use-item and attack in one tick), so chaining is order-free.
    @Override
    public void addPacketToQueue(ClientPacket packet) {
        lastHeard = System.nanoTime();
        if (packet instanceof ClientPongPacket pong) tickPing.pong(pong.id());
        outbox.heard();
        if (!InboundPackets.admit(this, packet)) return;
        packet = LegacyPlacementHalfFix.rewrite(packet, this, placementHalfGate);
        attackSync.intercept(packet, attackSyncGate, aimSyncStage);
    }

    // a keep-alive's answer skips addPacketToQueue
    @Override
    public void refreshAnswerKeepAlive(boolean answered) {
        super.refreshAnswerKeepAlive(answered);
        if (!answered || outbox == null) return; // Player's constructor calls this
        lastHeard = System.nanoTime();
        outbox.heard();
    }

    /** {@link FixesConfig#legacyTabSlots} from this player's scope chain, or null before the module is up. */
    private @Nullable Integer tabSlots() {
        Polyp polyp = Polyp.getInstance();
        if (!polyp.isInitialized()) return null;
        FixesSystem fixes = polyp.services().fixes();
        return fixes == null ? null : fixes.forClient(this).legacyTabSlots();
    }

    /** A fix toggle from this player's scope chain; false before the module is up. */
    private boolean fixEnabled(Function<FixesConfig, @Nullable FixToggleConfig> pick) {
        Polyp polyp = Polyp.getInstance();
        if (!polyp.isInitialized()) return false;
        FixesSystem fixes = polyp.services().fixes();
        if (fixes == null) return false;
        FixToggleConfig toggle = pick.apply(fixes.forClient(this));
        return toggle != null && toggle.enabled(this);
    }

    /**
     * A legacy client only (a modern use packet already carries the click aim): a bucket in the clicking hand reads
     * {@link FluidsConfig#bucketAimSync}, anything else {@link ProjectileConfig#useItemAimSync}.
     */
    private boolean useItemAimSyncEnabled(ClientPacket click) {
        Polyp polyp = Polyp.getInstance();
        if (!polyp.isInitialized() || !polyp.clientInfo().isLegacy(this)) return false;
        PlayerHand hand = switch (click) {
            case ClientUseItemPacket use -> use.hand();
            case ClientPlayerBlockPlacementPacket place -> place.hand();
            default -> PlayerHand.MAIN;
        };
        Material held = getItemInHand(hand).material();
        if (held == Material.BUCKET || held == Material.WATER_BUCKET || held == Material.LAVA_BUCKET) {
            FluidSystem fluids = polyp.services().fluids();
            return fluids != null && fluids.bucketAimSync(this);
        }
        ProjectileConfig cfg = polyp.profiles().resolve(this, MechanicsKeys.PROJECTILES);
        return cfg != null && Boolean.TRUE.equals(cfg.useItemAimSync);
    }

    /** {@link KnockbackConfig#experimentalAimSync} - all client versions (the attack packet never carried rotation). */
    private boolean attackAimSyncEnabled() {
        Polyp polyp = Polyp.getInstance();
        if (!polyp.isInitialized()) return false;
        KnockbackConfig cfg = polyp.profiles().resolve(this, MechanicsKeys.KNOCKBACK);
        return cfg != null && Boolean.TRUE.equals(cfg.experimentalAimSync);
    }

    /** Armed by {@code LegacySelfPlacementFix} while this player's own placement is processed; lets a passable block into their body. */
    @ApiStatus.Internal
    public void setSelfPlacing(boolean value) {
        this.selfPlacing = value;
    }

    @Override
    public boolean preventBlockPlacement() {
        return !selfPlacing && super.preventBlockPlacement();
    }
}
