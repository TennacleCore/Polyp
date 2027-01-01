package io.github.term4.polyp.platform.compatibility;

import io.github.term4.polyp.platform.clientmods.ModContext;
import io.github.term4.polyp.config.KeySet;
import io.github.term4.polyp.platform.clientmods.Capability;
import io.github.term4.polyp.platform.clientmods.ModSession;
import io.github.term4.polyp.platform.clientmods.ClientModState;
import net.kyori.adventure.key.Key;
import net.minestom.server.coordinate.Pos;
import net.minestom.server.component.DataComponents;
import net.minestom.server.entity.Entity;
import net.minestom.server.entity.Player;
import io.github.term4.polyp.Polyp;
import net.minestom.server.MinecraftServer;
import net.minestom.server.coordinate.BlockVec;
import io.github.term4.polyp.tracking.ClientFact;
import io.github.term4.polyp.tracking.ClientInfoTracker;
import io.github.term4.polyp.tracking.ClientVersion;
import net.minestom.server.entity.EntityPose;
import net.minestom.server.instance.block.Block;
import net.minestom.server.item.ItemStack;
import net.minestom.server.item.Material;
import net.minestom.server.item.component.AttackRange;
import net.minestom.server.item.component.BlocksAttacks;
import net.minestom.server.utils.Unit;
import io.github.term4.polyp.mechanics.blocking.BlockingSystem;
import io.github.term4.polyp.platform.PacketShapes;
import net.minestom.server.network.packet.server.ServerPacket;
import net.minestom.server.network.packet.server.SendablePacket;
import net.minestom.server.network.packet.server.play.EntityEquipmentPacket;
import net.minestom.server.network.packet.server.play.SetCursorItemPacket;
import net.minestom.server.network.packet.server.play.SetPlayerInventorySlotPacket;
import net.minestom.server.network.packet.server.play.SetSlotPacket;
import net.minestom.server.network.packet.server.play.WindowItemsPacket;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.BiFunction;
import java.util.stream.Collectors;

/**
 * Per-player cross-version compat state plus the pose/hitbox/eye/attack-box logic it drives. The policy is the held
 * {@link CompatConfig} (swapped whole by {@link #apply} - a profile push is a clean mode SWITCH, never a sticky merge);
 * the rest is operational/identity state. One instance per {@code PolypPlayer}, exposed via {@code compat()}.
 */
public final class CompatState {

    /** All-off policy (a modern client left untouched). */
    private static final CompatConfig OFF = CompatConfig.builder().build();

    /** Vanilla throwables whose modern client-side {@code use()} returns {@code SUCCESS} (source-verified), i.e. swings.
     *  A CLIENT-behavior fact, deliberately NOT derived from the projectile system's registered types - the swing happens
     *  client-side whether or not the preset throws the item. */
    private static final Set<Material> THROW_ON_USE = Set.of(Material.SNOWBALL, Material.EGG, Material.ENDER_PEARL,
            Material.WIND_CHARGE, Material.SPLASH_POTION, Material.LINGERING_POTION, Material.EXPERIENCE_BOTTLE);

    private static final Set<Material> SWORDS = Material.values().stream()
            .filter(m -> m.key().value().endsWith("_sword")).collect(Collectors.toUnmodifiableSet());

    /** View-only {@code blocks_attacks}: grants the client the BLOCK use animation; every gameplay field inert (the server's blocking system owns the damage). */
    private static final BlocksAttacks BLOCK_POSE = new BlocksAttacks(0f, 1f, List.of(), BlocksAttacks.ItemDamageFunction.DEFAULT, null, null, null);

    private @NotNull CompatConfig policy = OFF;
    private @NotNull CompatConfig.CompatContext ctx = new CompatConfig.CompatContext(null);
    private boolean attackCooldownRemoved = false;
    private double savedAttackSpeedBase = 4.0; // vanilla generic.attack_speed default until a removal captures the real base
    private boolean sprintStripped = false;
    private @Nullable CompatConfig.SprintGate sprintGate;
    private boolean swimGated;
    private boolean swimForbidden;
    private boolean swimmableSent = true;
    private @Nullable EntityPose interceptedPose;
    private final ClientModState mods;
    private int protocol = MinecraftServer.PROTOCOL_VERSION;
    private boolean legacyClient;
    public CompatState() { this(new ClientModState()); }

    private CompatState(ClientModState mods) { this.mods = mods; }

    /** What the scope set, before {@link CompatCatalog} narrowing; {@link #policy} is the scoped view. */
    private CompatConfig configured = OFF;

    /**
     * Adopts {@code config} for {@code subject} ({@code null} = all off, modern): every knob resolves against
     * that player from here on, scoped to what their client can take ({@link CompatCatalog}). Operational and
     * identity state is untouched, and the {@code attackHitboxMargin} re-send and attack-cooldown attribute stay
     * the caller's job - they touch the player.
     */
    public void apply(@Nullable CompatConfig config, @Nullable Entity subject) {
        CompatConfig next = config != null ? config : OFF;
        // a player with no provider re-applies on EVERY move packet, so the steady state must allocate nothing
        if (next != configured || ctx.subject() != subject) {
            this.configured = next;
            this.ctx = new CompatConfig.CompatContext(subject);
            this.policy = next.scopedTo(protocol);
        }
        Polyp polyp = Polyp.getInstance();
        if (subject instanceof Player player && polyp.isInitialized()) protocol(polyp.clientInfo().protocolOrAssumed(player));
    }

    /** The client's version, from {@link io.github.term4.polyp.tracking.ClientInfoTracker#protocolOrAssumed}: the knobs re-scope to it. */
    public void protocol(int protocol) {
        if (protocol == this.protocol) return;
        this.protocol = protocol;
        this.legacyClient = ClientVersion.isLegacy(protocol);
        this.policy = configured.scopedTo(protocol);
    }

    public @NotNull Set<EntityPose> disabledPoses() { return or(policy.disabledPoses(ctx), Set.of()); }
    public boolean restrictMovement() { return on(policy.restrictMovement(ctx)); }
    public boolean setbackMomentum() { return on(policy.setbackMomentum(ctx)); }
    public double setbackClearance() { return or(policy.setbackClearance(ctx), 0.0); }
    public boolean setbackRefusedBreak() { return or(policy.setbackRefusedBreak(ctx), true); }

    /** A block the client broke on its own screen. */
    record Dug(@NotNull Block block, long tick) {}
    /** By cell, until the server's block there changes. */
    private final Map<BlockVec, Dug> dug = new HashMap<>();
    @NotNull Map<BlockVec, Dug> dug() { return dug; }

    /** The setback the client has yet to answer. */
    record Setback(@NotNull Pos to, long tick) {}
    private @Nullable Setback setback;
    @Nullable Setback setback() { return setback; }
    void setSetback(@Nullable Setback v) { this.setback = v; }

    /** The last move let through. */
    record Step(@NotNull Pos from, @NotNull Pos to) {}
    private @Nullable Step lastStep;
    @Nullable Step lastStep() { return lastStep; }
    void setLastStep(@Nullable Step v) { this.lastStep = v; }
    /** Server hitbox/eye height stay at 1.8 dimensions regardless of pose (no crouch shrink). */
    public boolean legacyHitbox() { return on(policy.legacyHitbox(ctx)); }
    /** {@code attack_range.hitbox_margin} for the client's view of held items; {@code null} = untouched. */
    public @Nullable Float attackHitboxMargin() { return policy.attackHitboxMargin(ctx); }
    public @Nullable PlayerBox playerBox() { return policy.playerBox(ctx); }

    private @NotNull PlayerBox appliedBox = PlayerBox.STANDARD;
    /** What the player's own box was last set to. */
    public @NotNull PlayerBox appliedBox() { return appliedBox; }
    public void setAppliedBox(@NotNull PlayerBox box) { this.appliedBox = box; }
    public boolean disableOffhand() { return on(policy.disableOffhand(ctx)); }
    public boolean serverPlaceSound() { return on(policy.serverPlaceSound(ctx)); }
    public boolean restrictSprintSneak() { return on(policy.restrictSprintSneak(ctx)); }
    public boolean resetSprintOnSpawn() { return on(policy.resetSprintOnSpawn(ctx)); }
    public boolean restrictSprintUse() { return on(policy.restrictSprintUse(ctx)); }
    public boolean restrictSwimSpeed() { return on(policy.restrictSwimSpeed(ctx)); }
    public double swimFactor() { return or(policy.swimFactor(ctx), 1.25); }
    public double swimVerticalFactor() { return or(policy.swimVerticalFactor(ctx), 3.0); }
    /** Max blocks from the server eye to a placement's clicked point; {@code null} = unmanaged. */
    public @Nullable Double blockPlaceReach() { return policy.blockPlaceReach(ctx); }
    public boolean oldPlacement() { return on(policy.oldPlacement(ctx)); }

    /** Stairs land in a legacy placer's own body; {@code false} = the hypixel refusal. */
    public boolean legacySelfPlace() { return !Boolean.FALSE.equals(policy.legacySelfPlace(ctx)); }

    /** Whether this subject's modern attack cooldown (and its crosshair indicator) is off. */
    public boolean removeAttackCooldown() { return on(policy.removeAttackCooldown(ctx)); }
    public boolean suppressThrowSwing() { return on(policy.suppressThrowSwing(ctx)); }
    public boolean suppressUseSwing() { return on(policy.suppressUseSwing(ctx)); }

    private static boolean on(@Nullable Boolean v) { return Boolean.TRUE.equals(v); }
    private static <T> T or(@Nullable T v, T d) { return v != null ? v : d; }

    public boolean hookPredictionEscort() { return !Boolean.FALSE.equals(policy.hookPredictionEscort(ctx)); }

    /** Tracked so a profile swap restores the saved base only on a real change. */
    public boolean attackCooldownRemoved() { return attackCooldownRemoved; }
    public void setAttackCooldownRemoved(boolean v) { this.attackCooldownRemoved = v; }

    /** The {@code ATTACK_SPEED} base captured before the cooldown removal - restored on switch-off so an app-set base survives. */
    public double savedAttackSpeedBase() { return savedAttackSpeedBase; }
    public void setSavedAttackSpeedBase(double v) { this.savedAttackSpeedBase = v; }

    public boolean anySpeedRestriction() { return restrictSprintSneak() || restrictSprintUse() || restrictSwimSpeed(); }

    /** Whether {@code CompatMovement} forced sprint off and owes a restore (so a combat sprint-reset isn't undone). */
    public boolean sprintStripped() { return sprintStripped; }
    public void setSprintStripped(boolean v) { this.sprintStripped = v; }

    /**
     * The sprint gate this client holds in water it may not swim in, when {@link CompatConfig#NO_SWIMMING} falls
     * through to it ({@code null} = another lever). A zone that forbids water the profile leaves swimmable has no
     * gate of its own, so FOOD.
     */
    public @Nullable CompatConfig.SprintGate swimLever() {
        if (lever(CompatConfig.NO_SWIMMING) != CompatConfig.SWIM_GATE) return null;
        CompatConfig.SprintGate gate = policy.suppressSwim(ctx);
        return gate != null ? gate : CompatConfig.SprintGate.FOOD;
    }

    /** Whether this client's water swimmability rides its {@code minecraft:swimmable} tag. */
    public boolean usesSwimTag() {
        return protocolAtLeast(ClientVersion.SWIMMABLE_TAG_PROTOCOL)
                && !Boolean.FALSE.equals(policy.swimTag(ctx));
    }

    boolean swimOffWanted() {
        return ctx.subject() instanceof Player player
                ? CompatSprint.swimForbidden(player, profileForbidsSwim()) : profileForbidsSwim();
    }

    /** The profile's answer, before {@link SwimZones}: water here is not swimmable. */
    public boolean profileForbidsSwim() { return policy.suppressSwim(ctx) != null; }

    /** The last swim decision {@code CompatSprint} acted on. */
    public boolean swimForbidden() { return swimForbidden; }
    public void setSwimForbidden(boolean v) { this.swimForbidden = v; }

    /** What the client's {@code minecraft:swimmable} tag says of water; true until a tag packet changes it. */
    public boolean swimmableSent() { return swimmableSent; }
    public void setSwimmableSent(boolean v) { this.swimmableSent = v; }

    /** The always gate, unless a mod's {@code sprint_off} took it; every client has both gates. */
    public @Nullable CompatConfig.SprintGate suppressSprint() {
        return lever(CompatConfig.NO_SPRINT) == CompatConfig.SPRINT_GATE ? policy.suppressSprint(ctx) : null;
    }

    /** Duration of the BLINDNESS gate's per-tick refresh; {@code null} = 60 (safely above the 20-tick fog knee). */
    public int blindnessGateTicks() { return or(policy.blindnessGateTicks(ctx), 60); }

    /** The gate {@code CompatSprint} currently holds on the wire; dies with the player, so a relog starts clean. */
    public @Nullable CompatConfig.SprintGate sprintGate() { return sprintGate; }
    public void setSprintGate(@Nullable CompatConfig.SprintGate v) { this.sprintGate = v; }

    /** Whether the water gate wants the swim pose gone this tick. */
    public boolean swimGated() { return swimGated; }
    public void setSwimGated(boolean v) { this.swimGated = v; }

    public boolean isPoseDisabled(@NotNull EntityPose pose) {
        // the water gate implies the pose is unwanted, even in configs without disabledPoses
        return disabledPoses().contains(pose) || (pose == EntityPose.SWIMMING && swimGated);
    }

    /** Client mods that handshook, and what each took over; the enforcers skip what {@link ClientModState#defers} names. */
    public @NotNull ClientModState mods() { return mods; }

    /** After an arbitration. */
    public void deferralsChanged() {
        shortsChannel = channelOf(Capability.VELOCITY_SHORTS);
        pushChannel = channelOf(Capability.EXPLOSION_PUSH);
    }

    private @Nullable String channelOf(Capability wire) {
        ModSession mod = mods.defers(wire) ? mods.provider(wire) : null;
        return mod != null ? mod.channel(wire) : null;
    }

    /** The lever {@code effect} takes on this client; null when unwanted or none fits. */
    public @Nullable Lever lever(@NotNull Effect effect) { return effect.lever(this); }

    /** What this client's mods are asked for: {@code modCapabilities}, else each wanted effect whose chain reaches a mod first. */
    public @NotNull Set<Capability> wantedCapabilities() {
        Set<Capability> explicit = policy.modCapabilities(ctx);
        if (explicit != null) return explicit;
        Set<Capability> out = new HashSet<>();
        for (Effect effect : Effect.all()) {
            Capability c = effect.demand(this);
            if (c != null) out.add(c);
        }
        return out;
    }

    /** Whether the player may not turn {@code capability} off in their mod here. */
    public boolean requires(@NotNull Capability capability) {
        KeySet required = policy.requiredRules(ctx);
        return required != null && required.admits(Key.key(capability.id()));
    }

    public enum Barred {
        /** The player turned the server's rules off in their mod. */
        REFUSES,
        /** No mod of theirs takes a required rule. */
        LACKS
    }

    /** Why this client may not play in a world under {@code there}; null when it may. */
    public @Nullable Barred barred(@Nullable CompatConfig there) {
        if (there == null) return null;
        CompatState in = new CompatState(mods);
        in.protocol = protocol;
        in.legacyClient = legacyClient;
        in.ctx = ctx;
        in.policy = there.scopedTo(protocol);
        boolean needsMod = on(in.policy.requiresMod(ctx));
        if (!mods.refuses() && !needsMod) return null;
        for (Effect effect : Effect.all()) {
            Capability c = effect.needs(in);
            if (c == null || !in.requires(c)) continue;
            if (!mods.canTake(c)) {
                if (needsMod) return Barred.LACKS;
            } else if (mods.refuses()) return Barred.REFUSES;
        }
        return null;
    }

    public @NotNull Map<Capability, List<String>> modOrder() { return or(policy.modOrder(ctx), Map.of()); }

    /** Numbers for what the mods are asked for; a knob the server already reads goes along. */
    public @NotNull Map<Capability, Map<String, Double>> modValues() {
        Map<Capability, Map<String, Double>> values = new HashMap<>();
        Float margin = attackHitboxMargin();
        if (margin != null) values.put(Capability.PICK_MARGIN, Map.of("margin", (double) margin));
        PlayerBox box = playerBox();
        if (box != null) values.put(Capability.PLAYER_BOX, Map.of("width", box.width(), "height", box.height(), "eye", box.eye()));
        or(policy.modValues(ctx), Map.<Capability, Map<String, Double>>of()).forEach((c, set) -> {
            Map<String, Double> merged = new HashMap<>(values.getOrDefault(c, Map.of()));
            merged.putAll(set);
            values.put(c, merged);
        });
        return values;
    }

    public @NotNull Map<Capability, Map<String, List<Double>>> modChoices() { return or(policy.modChoices(ctx), Map.of()); }

    public boolean modDebug() { return on(policy.modDebug(ctx)); }

    public @Nullable ModContext modContext() { return policy.modContext(ctx); }

    <T> @Nullable T resolve(@NotNull BiFunction<CompatConfig, CompatConfig.CompatContext, T> knob) {
        return knob.apply(policy, ctx);
    }

    /** A physics aspect knob, else the {@code oldPhysics} bundle. */
    boolean physics(@NotNull BiFunction<CompatConfig, CompatConfig.CompatContext, Boolean> aspect) {
        Boolean v = resolve(aspect);
        return v != null ? v : on(policy.oldPhysics(ctx));
    }

    boolean has(@NotNull ClientFact fact) { return fact.holds(protocol, mods); }

    boolean protocolAtLeast(int protocol) { return this.protocol >= protocol; }

    // read for every packet this player is sent
    private volatile @Nullable String shortsChannel;
    private volatile @Nullable String pushChannel;

    /** Where this client's velocity goes as 1.8 shorts ({@link LegacyMotion}); null for the vanilla packet. */
    public @Nullable String velocityShortsChannel() { return shortsChannel; }

    /** Where the push of an explosion goes as floats; null for the vanilla packet. */
    public @Nullable String explosionPushChannel() { return pushChannel; }
    /** 1.8 and older, as {@link ClientInfoTracker#isLegacy} answers it. */
    public boolean legacyClient() { return legacyClient; }

    /** As {@link ClientInfoTracker#has} answers it. */
    public boolean does(@NotNull ClientFact fact) { return fact.holds(protocol, mods); }

    public void recordInterceptedPose(@NotNull EntityPose pose) { this.interceptedPose = pose; }

    /** Called once per tick before pose recomputation. */
    public void resetInterceptedPose() { this.interceptedPose = null; }

    /**
     * The pose the CLIENT believes it's in: the disabled pose intercepted this tick (crawl = {@code SWIMMING}), else the
     * authoritative {@code serverPose}. Lets the compat/reach layer read the client's belief while the server stays STANDING.
     */
    public @NotNull EntityPose clientPose(@NotNull EntityPose serverPose) {
        return interceptedPose != null ? interceptedPose : serverPose;
    }

    /**
     * The server-treated eye height (value (b) of the eye model): with {@code legacyHitbox} on, the fixed 1.8 preset
     * (the standing default already matches), so a crouching modern client still spawns/drowns at the 1.8 eye.
     */
    public double eyeHeight(double nativeEye, @NotNull EntityPose pose) {
        if (legacyHitbox() && pose == EntityPose.SNEAKING) return ClientEye.LEGACY_SNEAKING;
        PlayerBox box = playerBox();
        return box != null && pose == EntityPose.STANDING ? box.eye() : nativeEye;
    }

    /** Whether this client receives the {@code attack_range} stamp (echo counterpart: {@link #sanitizeInboundItem}). Not where a mod has pick_margin: the stamp would double it. */
    public boolean stampsAttackRange() {
        return lever(CompatConfig.PICK_MARGIN) == CompatConfig.ATTACK_RANGE_STAMP;
    }

    /** Whether this client gets the throwable reskin (echo counterpart: {@link #sanitizeInboundItem}).  */
    public boolean suppressesThrowSwing() {
        return lever(CompatConfig.THROW_SWING_OFF) == CompatConfig.THROW_RESKIN;
    }

    /** Whether this client's bare-fist swings get the {@code FakeHits} ray fill - the empty-hand half of the attack box.
     *  No version floor: an empty hand never carries {@code attack_range}, whatever the client reads. */
    public boolean fistRayHits() {
        return lever(CompatConfig.FIST_BORDER) == CompatConfig.FIST_RAY_FILL;
    }

    /** Animatium only RESTYLES an existing block pose, so it needs the stamp like any modern client. */
    public boolean swordBlockingPose() {
        return lever(CompatConfig.SWORD_BLOCK_POSE) == CompatConfig.BLOCKS_ATTACKS_STAMP;
    }

    /** A glide_off mod disables the glide too - the strip is harmless doubled, and covers a spoofed handshake. */
    public boolean stripsGlider() {
        return on(policy.disableElytraFlight(ctx));
    }

    /** Not mod-excluded: no capability covers it. */
    public boolean stripsUseCooldowns() {
        return on(policy.removeUseCooldowns(ctx));
    }

    /** Every client version enrolls in the shared no-push team - the OTHER side of a pair predicts its own push. */
    public boolean noEntityPush() {
        return on(policy.disableEntityPush(ctx));
    }

    /** The melee reach the attack-box advertises (stamped on items, used by the bare-fist ray); unset = 3 (1.8). */
    public float attackReach() {
        return or(policy.attackReach(ctx), 3f);
    }

    /**
     * Everything that decides how {@link #rewriteItems} renders this client's items. The config applier compares it
     * across a policy swap and re-sends the inventory on any change - comparing just the margin would leave stale views
     * when only a reskin/pose/strip knob differs.
     */
    public @NotNull List<Object> itemViewKey() {
        return Arrays.asList(
                stampsAttackRange() ? attackHitboxMargin() : null,
                stampsAttackRange() ? attackReach() : null,
                suppressesThrowSwing(), swordBlockingPose(), stripsGlider(), stripsUseCooldowns());
    }

    /** Whether {@link #rewriteItems} would change anything - lets senders keep the grouped/cached fast path. */
    public boolean rewritesItems() {
        return stampsAttackRange() || suppressesThrowSwing() || swordBlockingPose() || stripsGlider() || stripsUseCooldowns();
    }

    /**
     * Applies this client's view-only item rewrites to an outgoing packet; server items stay clean. Must cover every
     * item-carrying packet or a slot/cursor update (pickup, held swap, drag) reaches the client unrewritten until the
     * next full {@link WindowItemsPacket}.
     */
    public @NotNull SendablePacket rewriteItems(@NotNull SendablePacket packet) {
        ServerPacket server = PacketShapes.unwrapStateless(packet);
        if (!carriesItems(server)) return packet; // the shape first: the knobs below are five resolves
        Rewrites r = rewrites(); // read once per packet rather than per item
        if (!r.any()) return packet;
        return switch (server) {
            case SetSlotPacket p -> new SetSlotPacket(p.windowId(), p.stateId(), p.slot(), rewrite(p.itemStack(), r));
            case SetPlayerInventorySlotPacket p -> new SetPlayerInventorySlotPacket(p.slot(), rewrite(p.itemStack(), r));
            case WindowItemsPacket p -> new WindowItemsPacket(p.windowId(), p.stateId(),
                    p.items().stream().map(item -> rewrite(item, r)).toList(), rewrite(p.carriedItem(), r));
            case SetCursorItemPacket p -> new SetCursorItemPacket(rewrite(p.itemStack(), r));
            // another player's held item: a modern client reads the block POSE off blocks_attacks, so without the stamp
            // it never renders anyone else blocking. The other rewrites are the viewer's own first-person concern.
            case EntityEquipmentPacket p when r.blockPose() -> new EntityEquipmentPacket(p.entityId(),
                    p.equipments().entrySet().stream().collect(Collectors.toMap(Map.Entry::getKey, e -> blockPose(e.getValue()))));
            case null, default -> packet;
        };
    }

    /** {@code item} as this client is shown it: the per-item form of {@link #rewriteItems}. */
    public @NotNull ItemStack view(@NotNull ItemStack item) {
        Rewrites r = rewrites();
        return r.any() ? rewrite(item, r) : item;
    }

    /**
     * Inbound counterpart to {@link #rewriteItems}: undoes what an affected client echoes back through creative
     * (client-authoritative slots), so a view-only rewrite never becomes server state.
     */
    public @NotNull ItemStack sanitizeInboundItem(@NotNull ItemStack item) {
        ItemStack out = item;
        if (stampsAttackRange() && out.get(DataComponents.ATTACK_RANGE) != null) out = out.without(DataComponents.ATTACK_RANGE);
        if (suppressesThrowSwing()) out = restoreThrowable(out);
        if (swordBlockingPose() && SWORDS.contains(out.material())) out = out.without(DataComponents.BLOCKS_ATTACKS);
        // an echoed strip must not become a truly component-less server item: re-add the material's own default
        if (stripsGlider() && out.get(DataComponents.GLIDER) == null && ItemStack.of(out.material()).get(DataComponents.GLIDER) != null) {
            out = out.with(DataComponents.GLIDER, Unit.INSTANCE);
        }
        if (stripsUseCooldowns() && out.get(DataComponents.USE_COOLDOWN) == null) {
            var prototype = ItemStack.of(out.material()).get(DataComponents.USE_COOLDOWN);
            if (prototype != null) out = out.with(DataComponents.USE_COOLDOWN, prototype);
        }
        return out;
    }

    private static boolean carriesItems(@Nullable ServerPacket packet) {
        return packet instanceof SetSlotPacket || packet instanceof SetPlayerInventorySlotPacket
                || packet instanceof WindowItemsPacket || packet instanceof SetCursorItemPacket
                || packet instanceof EntityEquipmentPacket;
    }

    private record Rewrites(boolean range, boolean throwSwing, boolean blockPose, boolean glider, boolean cooldowns) {
        boolean any() { return range || throwSwing || blockPose || glider || cooldowns; }
    }

    private Rewrites rewrites() {
        return new Rewrites(stampsAttackRange(), suppressesThrowSwing(), swordBlockingPose(), stripsGlider(), stripsUseCooldowns());
    }

    private ItemStack rewrite(ItemStack item, Rewrites r) {
        if (r.range()) item = withAttackRange(item);
        if (r.throwSwing()) item = reskinThrowable(item);
        if (r.blockPose()) item = blockPose(item);
        if (r.glider() && item.get(DataComponents.GLIDER) != null) item = item.without(DataComponents.GLIDER);
        if (r.cooldowns() && item.get(DataComponents.USE_COOLDOWN) != null) item = item.without(DataComponents.USE_COOLDOWN);
        return item;
    }

    /** Honours the per-item opt-out: stamping one would have the client predict a raise the server then refuses. */
    private ItemStack blockPose(ItemStack item) {
        if (!SWORDS.contains(item.material()) || item.get(DataComponents.BLOCKS_ATTACKS) != null
                || Boolean.FALSE.equals(item.getTag(BlockingSystem.BLOCKABLE))) return item;
        return item.with(DataComponents.BLOCKS_ATTACKS, BLOCK_POSE);
    }

    private ItemStack withAttackRange(ItemStack item) {
        // respect an item's own attack_range (minigame weapon, spear); also keeps a creative-echoed stamp
        // from being re-stamped onto itself
        if (item.isAir() || item.get(DataComponents.ATTACK_RANGE) != null) return item;
        return item.with(DataComponents.ATTACK_RANGE, new AttackRange(0f, attackReach(), 0f, 5f, policy.attackHitboxMargin(ctx), 1f));
    }

    private ItemStack reskinThrowable(ItemStack item) {
        Material original = item.material();
        if (!THROW_ON_USE.contains(original)) return item;
        // PAPER's use() PASSes -> no client swing, use_item still sent. Name and stack are re-applied as the original's
        // EFFECTIVE values (get() resolves override-or-default) so paper's "Paper"/64 never show.
        return item.withMaterial(Material.PAPER)
                .withItemModel(original.key().asString())
                .with(DataComponents.ITEM_NAME, item.get(DataComponents.ITEM_NAME))
                .withMaxStackSize(item.get(DataComponents.MAX_STACK_SIZE));
    }

    /** Inverse of {@link #reskinThrowable} for a creative echo: the re-applied name/stack equal the true item's defaults, so only the marker needs dropping. */
    private ItemStack restoreThrowable(ItemStack item) {
        if (item.material() != Material.PAPER) return item;
        String model = item.get(DataComponents.ITEM_MODEL);
        Material original = model != null ? Material.fromKey(model) : null;
        if (original == null || !THROW_ON_USE.contains(original)) return item;
        return item.withMaterial(original).without(DataComponents.ITEM_MODEL);
    }
}
