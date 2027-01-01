package io.github.term4.polyp.platform.compatibility;

import io.github.term4.polyp.platform.clientmods.ModContext;
import io.github.term4.polyp.platform.clientmods.Capability;
import io.github.term4.polyp.tracking.ClientFact;
import net.minestom.server.entity.EntityPose;
import net.minestom.server.entity.Entity;
import io.github.term4.polyp.config.SubjectContext;
import io.github.term4.polyp.config.FieldValue;
import io.github.term4.polyp.config.KeySet;
import io.github.term4.polyp.codegen.GenerateBuilder;
import io.github.term4.polyp.tracking.ClientVersion;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Immutable cross-version compatibility config: per-scope knobs that present consistent (typically 1.8-style)
 * mechanics to mixed-version clients. Scoped via {@code MechanicsProfile.compat}, pushed to {@code PolypPlayer}
 * by {@code PlayerConfigApplier}. Plain values (platform knobs, not per-hit); unset ({@code null}) = unmanaged.
 */
@GenerateBuilder
public final class CompatConfig {

    /** Poses the server forces back to {@code STANDING}; the gameplay half is {@link #restrictMovement}. Empty = none disabled. */
    public final @Nullable FieldValue<CompatContext, Set<EntityPose>> disabledPoses;
    // in-water swim and the squeeze-crawl are both Pose.SWIMMING
    public static final Effect SWIM_POSE_OFF = Effect.of("swim_pose_off", s -> s.disabledPoses().contains(EntityPose.SWIMMING),
            Lever.NATIVE, Lever.mod(Capability.SWIM_POSE_OFF));
    public static final Effect CRAWL_OFF = Effect.of("crawl_off", s -> s.disabledPoses().contains(EntityPose.SWIMMING),
            Lever.NATIVE, Lever.mod(Capability.CRAWL_POSE_OFF));
    public static final Effect GLIDE_POSE_OFF = Effect.of("glide_pose_off", s -> s.disabledPoses().contains(EntityPose.FALL_FLYING),
            Lever.NATIVE, Lever.mod(Capability.GLIDE_POSE_OFF));
    /**
     * Hold a {@link SprintGate} shut while the client stands in water deep enough for the swim pose (a second water
     * cell above or below the feet cell; the pose starts only once the eye goes under), so it never sprints into it.
     * Modern clients without a swim_pose_off mod, never creative/spectator: mayfly bypasses the client's food gate.
     */
    public final @Nullable FieldValue<CompatContext, SprintGate> suppressSwim;
    /** 26.4+ clients swim only in fluids their {@code minecraft:swimmable} tag holds: take water out of it instead of
     *  holding a sprint gate. {@code null} = on; older clients keep the gate. {@link SwimZones} override where. */
    public final @Nullable FieldValue<CompatContext, Boolean> swimTag;
    public static final Lever SWIMMABLE_TAG = Lever.server("swimmable_tag", CompatState::usesSwimTag);
    public static final Lever SWIM_GATE = Lever.server("swim_gate");
    /** Where water may not be swum in: {@link SwimZones}, else {@link #suppressSwim}. */
    public static final Effect NO_SWIMMING = Effect.of("no_swimming", CompatState::swimOffWanted,
            Lever.NATIVE, Lever.mod(Capability.SWIM_POSE_OFF), SWIMMABLE_TAG, SWIM_GATE);
    /** Hold a {@link SprintGate} shut always: no sprinting, on any client. Never creative/spectator; wins over {@link #suppressSwim}. */
    public final @Nullable FieldValue<CompatContext, SprintGate> suppressSprint;
    public static final Lever SPRINT_GATE = Lever.server("sprint_gate");
    public static final Effect NO_SPRINT = Effect.of("no_sprint", s -> s.resolve(CompatConfig::suppressSprint) != null,
            Lever.mod(Capability.SPRINT_OFF), SPRINT_GATE);
    /**
     * Effect duration of the {@link SprintGate#BLINDNESS} refresh, re-sent every tick; {@code null} = 60. The client's
     * fog saturates at 20 ticks - below that it sits in the fade region and the per-tick refresh makes it strobe.
     */
    public final @Nullable FieldValue<CompatContext, Integer> blindnessGateTicks;
    /** Reject a move that newly places the SERVER hitbox in block collision - a client rendering itself crawling can't traverse a gap its server hitbox can't fit. */
    public final @Nullable FieldValue<CompatContext, Boolean> restrictMovement;
    /** A {@link #restrictMovement} setback sends the refused move's momentum back as a velocity; off = a dead stop. */
    public final @Nullable FieldValue<CompatContext, Boolean> setbackMomentum;
    /** A {@link #restrictMovement} setback skips a position nearer than this to the block entered, for the move before it; {@code null} = 0. */
    public final @Nullable FieldValue<CompatContext, Double> setbackClearance;
    /** Whether {@link #restrictMovement} holds a player out of a block whose break the server refused; {@code null} = true. */
    public final @Nullable FieldValue<CompatContext, Boolean> setbackRefusedBreak;
    /** Server box stays at standing dimensions (no crouch shrink) + 1.8 eye heights (1.54 sneaking); the client still renders its own pose. */
    public final @Nullable FieldValue<CompatContext, Boolean> legacyHitbox;
    public static final Effect SNEAK_HEIGHT = Effect.knob("sneak_height", CompatConfig::legacyHitbox,
            Lever.NATIVE, Lever.mod(Capability.LEGACY_SNEAK_HEIGHT));
    /** Standing box and eye, the server's and a mod's; {@code null} = the entity type's. Only a mod can show other numbers. */
    public final @Nullable FieldValue<CompatContext, PlayerBox> playerBox;
    public static final Effect PLAYER_BOX = Effect.of("player_box", s -> s.playerBox() != null && !s.playerBox().standard(),
            Lever.mod(Capability.PLAYER_BOX));
    /** {@code attack_range.hitbox_margin} (1.8 = {@code 0.1f}, modern 0.3). Held-item only - bare-hand hardcodes 0
     *  client-side. The server pads by it for every modern client; only 1.21.11+ can be stamped with it. */
    public final @Nullable FieldValue<CompatContext, Float> attackHitboxMargin;
    // below 1.21.11 Via backs the component up into custom_data: junk NBT that breaks pick block
    public static final Lever ATTACK_RANGE_STAMP = Lever.server("attack_range",
            s -> s.protocolAtLeast(ClientVersion.ATTACK_RANGE_PROTOCOL));
    public static final Effect PICK_MARGIN = Effect.of("pick_margin", s -> s.attackHitboxMargin() != null,
            Lever.NATIVE, Lever.mod(Capability.PICK_MARGIN), ATTACK_RANGE_STAMP);
    /** F-swap + offhand-slot clicks cancelled; no effect on 1.8 clients. */
    public final @Nullable FieldValue<CompatContext, Boolean> disableOffhand;
    public static final Effect OFFHAND_OFF = Effect.knob("offhand_off", CompatConfig::disableOffhand,
            Lever.NATIVE, Lever.mod(Capability.OFFHAND_OFF));
    /** A mod's client leaves its own place sound to the server's, as 1.8 does; off = it plays its own at once, as modern does. */
    public final @Nullable FieldValue<CompatContext, Boolean> serverPlaceSound;
    /** No recipe book in the inventory and crafting screens. Only a mod can hide it. */
    public final @Nullable FieldValue<CompatContext, Boolean> disableRecipeBook;
    public static final Effect RECIPE_BOOK_OFF = Effect.knob("recipe_book_off", CompatConfig::disableRecipeBook,
            Lever.NATIVE, Lever.mod(Capability.RECIPE_BOOK_OFF));
    /** Cancel the sprint speed boost while sneaking (1.8 can't sprint-sneak). */
    public final @Nullable FieldValue<CompatContext, Boolean> restrictSprintSneak;
    /** Cancel the sprint speed boost while using an item (1.8 can't sprint-use). */
    public final @Nullable FieldValue<CompatContext, Boolean> restrictSprintUse;
    public static final Lever SPRINT_STRIP = Lever.server("sprint_strip");
    public static final Effect SPRINT_SNEAK = Effect.knob("sprint_sneak", CompatConfig::restrictSprintSneak,
            Lever.NATIVE, Lever.mod(Capability.SPRINT_SNEAK), SPRINT_STRIP);
    public static final Effect SPRINT_USE = Effect.knob("sprint_use", CompatConfig::restrictSprintUse,
            Lever.NATIVE, Lever.mod(Capability.SPRINT_ITEM_USE), SPRINT_STRIP);
    /** Clear the server's sprint flag on every arrival (a non-first spawn); off = it follows the client's entity,
     *  cleared only where a respawn packet recreates it. */
    public final @Nullable FieldValue<CompatContext, Boolean> resetSprintOnSpawn;
    /** Cancel the sprint speed boost while in water (caps modern fast-swim toward 1.8). */
    public final @Nullable FieldValue<CompatContext, Boolean> restrictSwimSpeed;
    /** Horizontal divisor for the {@link #restrictSwimSpeed} dampen (higher = slower); {@code null} = 1.25. */
    public final @Nullable FieldValue<CompatContext, Double> swimFactor;
    /** Vertical divisor for the {@link #restrictSwimSpeed} dampen (stronger - holding space re-adds swim-up); {@code null} = 3.0. */
    public final @Nullable FieldValue<CompatContext, Double> swimVerticalFactor;
    /** {@code attack_range} reach stamped alongside {@link #attackHitboxMargin} (1.8 = 3 blocks); {@code null} = 3. */
    public final @Nullable FieldValue<CompatContext, Float> attackReach;
    /** Max blocks from the SERVER eye to a placement's clicked point; farther is cancelled (modern sneak-bridge over-reach). Pair with {@link #legacyHitbox}. */
    public final @Nullable FieldValue<CompatContext, Double> blockPlaceReach;
    /** No placing against an air cell. Enforced client-side (client mod) AND server-side ({@code CompatPlacement}, any client). */
    public final @Nullable FieldValue<CompatContext, Boolean> oldPlacement;
    public static final Effect LEGACY_PLACEMENT = Effect.knob("legacy_placement", CompatConfig::oldPlacement,
            Lever.NATIVE, Lever.mod(Capability.LEGACY_PLACEMENT));
    /** A LEGACY placer lands stairs in their own body, as a 1.8 client on Paper does; {@code null} = on.
     *  {@code false} = the hypixel refusal: they bounce. Nothing else lands there either way. */
    public final @Nullable FieldValue<CompatContext, Boolean> legacySelfPlace;
    /** Remove the modern attack cooldown + crosshair indicator (huge {@code ATTACK_SPEED}). Server-side, any client. */
    public final @Nullable FieldValue<CompatContext, Boolean> removeAttackCooldown;
    // still flashes on a modern client at every item switch
    public static final Effect ATTACK_INDICATOR_OFF = Effect.knob("attack_indicator_off", CompatConfig::removeAttackCooldown,
            Lever.NATIVE, Lever.mod(Capability.ATTACK_INDICATOR_OFF));
    /** No arm-swing when a modern client throws a projectile: its inventory VIEW shows a non-usable reskin; the server item stays the real snowball/egg/pearl. */
    public final @Nullable FieldValue<CompatContext, Boolean> suppressThrowSwing;
    // below 1.21.2 there is no item_model to carry the look: it renders as paper
    public static final Lever THROW_RESKIN = Lever.server("throw_reskin",
            s -> s.protocolAtLeast(ClientVersion.ITEM_MODEL_PROTOCOL));
    /** A legacy_animations mod keys its animations off the real item, so it gets no reskin. */
    public static final Effect THROW_SWING_OFF = Effect.knob("throw_swing_off", CompatConfig::suppressThrowSwing,
            Lever.NATIVE, Lever.mod(Capability.THROW_SWING_OFF), Lever.mod(Capability.LEGACY_ANIMATIONS), THROW_RESKIN);
    /** Viewers see no arm swing for a 26.3+ client's uses and placements, which it leaves to the server; its own screen still shows one. */
    public final @Nullable FieldValue<CompatContext, Boolean> suppressUseSwing;
    /** Server-side ray fill for a modern client's bare-fist swings: {@link #attackHitboxMargin} only rides items, so an empty hand still picks with margin 0. */
    public final @Nullable FieldValue<CompatContext, Boolean> fistRayHits;
    public static final Lever FIST_RAY_FILL = Lever.server("fist_ray_fill");
    public static final Effect FIST_BORDER = Effect.knob("fist_border", CompatConfig::fistRayHits,
            Lever.has("pick_border", ClientFact.PICK_BORDER), FIST_RAY_FILL);
    /** {@code blocks_attacks} stamped on swords in a modern client's VIEW, so a right-click hold shows the native block animation; the server's blocking system stays damage-authoritative. */
    public final @Nullable FieldValue<CompatContext, Boolean> swordBlockingPose;
    public static final Lever BLOCKS_ATTACKS_STAMP = Lever.server("blocks_attacks",
            s -> s.protocolAtLeast(ClientVersion.BLOCKS_ATTACKS_PROTOCOL));
    /** The stamp ahead of the mod: {@code sword_block_pose} is for the clients that cannot read it. */
    public static final Effect SWORD_BLOCK_POSE = Effect.knob("sword_block_pose", CompatConfig::swordBlockingPose,
            Lever.NATIVE, BLOCKS_ATTACKS_STAMP, Lever.mod(Capability.SWORD_BLOCK_POSE));
    /** {@code use_cooldown} stripped from a modern client's item VIEW - the client self-applies it (ender pearl 1s) even without server packets. */
    public final @Nullable FieldValue<CompatContext, Boolean> removeUseCooldowns;

    /** 1.8 water/lava movement (drag/gravity, no swim sprint/buoyancy, no lava current). */
    public final @Nullable FieldValue<CompatContext, Boolean> legacyFluids;
    public static final Effect LEGACY_FLUIDS = Effect.knob("legacy_fluids", CompatConfig::legacyFluids,
            Lever.NATIVE, Lever.mod(Capability.LEGACY_FLUIDS));
    /** {@code glider} stripped from every modern client's item VIEW, so the client never attempts a glide (a glide_off mod also disables it - harmless doubled). */
    public final @Nullable FieldValue<CompatContext, Boolean> disableElytraFlight;
    public static final Effect GLIDE_OFF = Effect.knob("glide_off", CompatConfig::disableElytraFlight,
            Lever.NATIVE, Lever.mod(Capability.GLIDE_OFF));
    /** Opt-out for the hook prediction escort (default ON): on a silent hook wire, a viewer that can't predict the hook's water physics gets a dense server wire through the water window. */
    public final @Nullable FieldValue<CompatContext, Boolean> hookPredictionEscort;
    /** 1.8 creative/spectator flight (sneaking while flying slows horizontal). */
    public final @Nullable FieldValue<CompatContext, Boolean> oldFlight;
    public static final Effect LEGACY_FLIGHT = Effect.knob("legacy_flight", CompatConfig::oldFlight,
            Lever.NATIVE, Lever.mod(Capability.LEGACY_FLIGHT));
    /** Starting an item use while mining, as 1.7 does; 1.8.9 refuses it as modern does. */
    public final @Nullable FieldValue<CompatContext, Boolean> leftClickItemUsage;
    public static final Effect LEFT_CLICK_ITEM_USE = Effect.knob("left_click_item_use", CompatConfig::leftClickItemUsage,
            Lever.has("1.7", ClientFact.USES_WHILE_MINING), Lever.mod(Capability.LEFT_CLICK_ITEM_USE));
    /** Mining on while an item is in use, as 1.7 does. */
    public final @Nullable FieldValue<CompatContext, Boolean> miningItemUsage;
    public static final Effect MINING_ITEM_USE = Effect.knob("mining_item_use", CompatConfig::miningItemUsage,
            Lever.has("1.7", ClientFact.MINES_WHILE_USING), Lever.mod(Capability.MINING_ITEM_USE));
    /** No 10-tick wait after a swing at nothing, as in 1.7. */
    public final @Nullable FieldValue<CompatContext, Boolean> removeMissPenalty;
    public static final Effect MISS_PENALTY = Effect.knob("miss_penalty", CompatConfig::removeMissPenalty,
            Lever.has("1.7", ClientFact.NO_MISS_PENALTY), Lever.mod(Capability.MISS_PENALTY));
    /** No auto-crouch under a low ceiling (1.8 sneak is shift-only). */
    public final @Nullable FieldValue<CompatContext, Boolean> disableAutoSneak;
    public static final Effect AUTO_SNEAK_OFF = Effect.knob("auto_sneak_off", CompatConfig::disableAutoSneak,
            Lever.NATIVE, Lever.mod(Capability.AUTO_SNEAK_OFF));
    /** Bundle for the physics aspects below: {@code true} enables all; each per-aspect knob overrides it. */
    public final @Nullable FieldValue<CompatContext, Boolean> oldPhysics;
    /** 1.8 parkour momentum threshold; {@code null} follows {@link #oldPhysics}. */
    public final @Nullable FieldValue<CompatContext, Boolean> oldMomentum;
    /** 1.8 beds don't bounce; {@code null} follows {@link #oldPhysics}. */
    public final @Nullable FieldValue<CompatContext, Boolean> disableBedBounce;
    /** Honey acts like a plain block (no slide/slowdown); {@code null} follows {@link #oldPhysics}. */
    public final @Nullable FieldValue<CompatContext, Boolean> disableHoneyPhysics;
    /** No bubble-column push; {@code null} follows {@link #oldPhysics}. */
    public final @Nullable FieldValue<CompatContext, Boolean> disableBubbleColumn;
    public static final Effect LEGACY_MOMENTUM = Effect.of("legacy_momentum", s -> s.physics(CompatConfig::oldMomentum),
            Lever.NATIVE, Lever.mod(Capability.LEGACY_MOMENTUM));
    public static final Effect BED_BOUNCE_OFF = Effect.of("bed_bounce_off", s -> s.physics(CompatConfig::disableBedBounce),
            Lever.NATIVE, Lever.mod(Capability.BED_BOUNCE_OFF));
    public static final Effect HONEY_OFF = Effect.of("honey_off", s -> s.physics(CompatConfig::disableHoneyPhysics),
            Lever.NATIVE, Lever.mod(Capability.HONEY_OFF));
    public static final Effect BUBBLE_COLUMN_OFF = Effect.of("bubble_column_off", s -> s.physics(CompatConfig::disableBubbleColumn),
            Lever.NATIVE, Lever.mod(Capability.BUBBLE_COLUMN_OFF));
    /** 1.8 key strengths; {@code null} follows {@link #oldPhysics}. */
    public final @Nullable FieldValue<CompatContext, Boolean> oldInput;
    /** 1.8 sprint starts and stops; {@code null} follows {@link #oldPhysics}. */
    public final @Nullable FieldValue<CompatContext, Boolean> oldSprint;
    /** 1.8 jump height and delay; {@code null} follows {@link #oldPhysics}. */
    public final @Nullable FieldValue<CompatContext, Boolean> oldJump;
    /** 1.8 ground and air speed; {@code null} follows {@link #oldPhysics}. */
    public final @Nullable FieldValue<CompatContext, Boolean> oldFriction;
    /** 1.8 ladders and vines; {@code null} follows {@link #oldPhysics}. */
    public final @Nullable FieldValue<CompatContext, Boolean> oldClimbing;
    /** 1.8 collision order and stepping; {@code null} follows {@link #oldPhysics}. */
    public final @Nullable FieldValue<CompatContext, Boolean> oldCollision;
    /** Sneaking holds at a block drop, not 0.6; {@code null} follows {@link #oldPhysics}. */
    public final @Nullable FieldValue<CompatContext, Boolean> oldSneakEdge;
    /** 1.8 slime bounce and slowdown; {@code null} follows {@link #oldPhysics}. */
    public final @Nullable FieldValue<CompatContext, Boolean> oldSlime;
    /** 1.8 soul sand slowdown; {@code null} follows {@link #oldPhysics}. */
    public final @Nullable FieldValue<CompatContext, Boolean> oldSoulSand;
    /** 1.8 movement packet rules; {@code null} follows {@link #oldPhysics}. */
    public final @Nullable FieldValue<CompatContext, Boolean> oldMovePackets;
    /** 1.8 block shapes, to walk on and aim at; {@code null} follows {@link #oldPhysics}. */
    public final @Nullable FieldValue<CompatContext, Boolean> oldBlockShapes;
    public static final Effect LEGACY_INPUT = Effect.of("legacy_input", s -> s.physics(CompatConfig::oldInput),
            Lever.NATIVE, Lever.mod(Capability.LEGACY_INPUT));
    public static final Effect LEGACY_SPRINT = Effect.of("legacy_sprint", s -> s.physics(CompatConfig::oldSprint),
            Lever.NATIVE, Lever.mod(Capability.LEGACY_SPRINT));
    public static final Effect LEGACY_JUMP = Effect.of("legacy_jump", s -> s.physics(CompatConfig::oldJump),
            Lever.NATIVE, Lever.mod(Capability.LEGACY_JUMP));
    public static final Effect LEGACY_FRICTION = Effect.of("legacy_friction", s -> s.physics(CompatConfig::oldFriction),
            Lever.NATIVE, Lever.mod(Capability.LEGACY_FRICTION));
    public static final Effect LEGACY_CLIMBING = Effect.of("legacy_climbing", s -> s.physics(CompatConfig::oldClimbing),
            Lever.NATIVE, Lever.mod(Capability.LEGACY_CLIMBING));
    public static final Effect LEGACY_COLLISION = Effect.of("legacy_collision", s -> s.physics(CompatConfig::oldCollision),
            Lever.NATIVE, Lever.mod(Capability.LEGACY_COLLISION));
    public static final Effect SNEAK_EDGE = Effect.of("sneak_edge", s -> s.physics(CompatConfig::oldSneakEdge),
            Lever.NATIVE, Lever.mod(Capability.SNEAK_EDGE));
    public static final Effect LEGACY_SLIME = Effect.of("legacy_slime", s -> s.physics(CompatConfig::oldSlime),
            Lever.NATIVE, Lever.mod(Capability.LEGACY_SLIME));
    public static final Effect LEGACY_SOUL_SAND = Effect.of("legacy_soul_sand", s -> s.physics(CompatConfig::oldSoulSand),
            Lever.NATIVE, Lever.mod(Capability.LEGACY_SOUL_SAND));
    public static final Effect LEGACY_MOVE_PACKETS = Effect.of("legacy_move_packets", s -> s.physics(CompatConfig::oldMovePackets),
            Lever.NATIVE, Lever.mod(Capability.LEGACY_MOVE_PACKETS));
    public static final Effect LEGACY_BLOCKS = Effect.of("legacy_blocks", s -> s.physics(CompatConfig::oldBlockShapes),
            Lever.NATIVE, Lever.mod(Capability.LEGACY_BLOCKS));
    /** No entity-collision shove: a shared no-push TEAM for any modern client + a mod's entity_push_off. An app running its own teams must disable this and set collisionRule NEVER on them. */
    public final @Nullable FieldValue<CompatContext, Boolean> disableEntityPush;
    public static final Effect ENTITY_PUSH_OFF = Effect.knob("entity_push_off", CompatConfig::disableEntityPush,
            Lever.NATIVE, Lever.mod(Capability.ENTITY_PUSH_OFF));
    /** 1.8 swings, then attacks, and predicts its own slowdown from a Knockback sword. */
    public final @Nullable FieldValue<CompatContext, Boolean> legacyAttack;
    public static final Effect LEGACY_ATTACK = Effect.knob("legacy_attack", CompatConfig::legacyAttack,
            Lever.NATIVE, Lever.mod(Capability.LEGACY_ATTACK));
    /** 1.8 ends a use when its stack is rewritten, and takes no other word from the server about it. */
    public final @Nullable FieldValue<CompatContext, Boolean> legacyItemUse;
    public static final Effect LEGACY_ITEM_USE = Effect.knob("legacy_item_use", CompatConfig::legacyItemUse,
            Lever.NATIVE, Lever.mod(Capability.LEGACY_ITEM_USE));
    /** 1.8 keeps an input held through a fullscreen toggle until it is pressed again. */
    public final @Nullable FieldValue<CompatContext, Boolean> fullscreenHold;
    public static final Effect FULLSCREEN_HOLD = Effect.knob("fullscreen_hold", CompatConfig::fullscreenHold,
            Lever.NATIVE, Lever.mod(Capability.FULLSCREEN_HOLD));
    public final @Nullable FieldValue<CompatContext, Boolean> suppressDropSwing;
    public static final Effect DROP_SWING_OFF = Effect.knob("drop_swing_off", CompatConfig::suppressDropSwing,
            Lever.NATIVE, Lever.mod(Capability.DROP_SWING_OFF));
    /** A right click on an entity; lighting a creeper still swings. */
    public final @Nullable FieldValue<CompatContext, Boolean> suppressEntityUseSwing;
    public static final Effect ENTITY_USE_SWING_OFF = Effect.knob("entity_use_swing_off", CompatConfig::suppressEntityUseSwing,
            Lever.NATIVE, Lever.mod(Capability.ENTITY_USE_SWING_OFF));
    /** Other bodies glide to each packet's place in 1.8's steps. */
    public final @Nullable FieldValue<CompatContext, Boolean> legacyInterpolation;
    public static final Effect LEGACY_INTERPOLATION = Effect.knob("legacy_interpolation", CompatConfig::legacyInterpolation,
            Lever.NATIVE, Lever.mod(Capability.LEGACY_INTERPOLATION));
    /** 1.8 does not predict its drop. */
    public final @Nullable FieldValue<CompatContext, Boolean> oldDrop;
    public static final Effect LEGACY_DROP = Effect.knob("legacy_drop", CompatConfig::oldDrop,
            Lever.NATIVE, Lever.mod(Capability.LEGACY_DROP));
    /** A 1.8 client crits while it sprints, and draws its own Sharpness sparkles. */
    public final @Nullable FieldValue<CompatContext, Boolean> legacyCrits;
    public static final Effect LEGACY_CRITS = Effect.knob("legacy_crits", CompatConfig::legacyCrits,
            Lever.NATIVE, Lever.mod(Capability.LEGACY_CRITS));
    /** A fire charge places no fire on its own screen: 1.8 waits for the server's. */
    public final @Nullable FieldValue<CompatContext, Boolean> legacyFireCharge;
    public static final Effect LEGACY_FIRE_CHARGE = Effect.knob("legacy_fire_charge", CompatConfig::legacyFireCharge,
            Lever.NATIVE, Lever.mod(Capability.LEGACY_FIRE_CHARGE));
    /** 1.8 block hardness and tool speed. */
    public final @Nullable FieldValue<CompatContext, Boolean> oldMining;
    public static final Effect LEGACY_MINING = Effect.knob("legacy_mining", CompatConfig::oldMining,
            Lever.NATIVE, Lever.mod(Capability.LEGACY_MINING));
    /** Right clicks 1.8 had no use for are not predicted. */
    public final @Nullable FieldValue<CompatContext, Boolean> disableModernUses;
    public static final Effect MODERN_USES_OFF = Effect.knob("modern_uses_off", CompatConfig::disableModernUses,
            Lever.NATIVE, Lever.mod(Capability.MODERN_USES_OFF));
    /** A mod breaks snowballs and eggs on its own screen; the others are sent the particles. */
    public final @Nullable FieldValue<CompatContext, Boolean> nativeImpactParticles;
    public static final Effect IMPACT_PARTICLES = Effect.knob("impact_particles", CompatConfig::nativeImpactParticles,
            Lever.NATIVE, Lever.mod(Capability.IMPACT_PARTICLES));
    /** A stack of zero ({@link LegacyZeroCountBridge}) shows its 0. */
    public final @Nullable FieldValue<CompatContext, Boolean> zeroCounts;
    public static final Effect ZERO_COUNTS = Effect.knob("zero_counts", CompatConfig::zeroCounts,
            Lever.NATIVE, Lever.mod(Capability.ZERO_COUNTS));
    /** An explosion's push as 1.8's floats, for clients advertising {@code explosion_push}. */
    public final @Nullable FieldValue<CompatContext, Boolean> nativeExplosionPush;
    public static final Effect EXPLOSION_PUSH = Effect.knob("explosion_push", CompatConfig::nativeExplosionPush,
            Lever.mod(Capability.EXPLOSION_PUSH));
    /** Byte-exact 1.8 velocity (3 shorts) for clients advertising {@code velocity_shorts}; never sent to clients without the decoder. */
    public final @Nullable FieldValue<CompatContext, Boolean> nativeShortVelocity;
    public static final Effect VELOCITY_SHORTS = Effect.knob("velocity_shorts", CompatConfig::nativeShortVelocity,
            Lever.mod(Capability.VELOCITY_SHORTS));
    /** What to ask client mods for, in place of what the effects above ask. */
    public final @Nullable FieldValue<CompatContext, Set<Capability>> modCapabilities;
    /** Per capability, the mod ids to prefer, first wins; unlisted mods follow by their own priority. */
    public final @Nullable FieldValue<CompatContext, Map<Capability, List<String>>> modOrder;
    /** Numbers for a capability, by the mod's own keys, over the 1.8 ones it starts with. */
    public final @Nullable FieldValue<CompatContext, Map<Capability, Map<String, Double>>> modValues;
    /** Values of a capability's key the player may pick among in their mod, the first the default. Key {@code on} offers the rule itself: 1 on, 0 off. */
    public final @Nullable FieldValue<CompatContext, Map<Capability, Map<String, List<Double>>>> modChoices;
    /** Which of the rules asked of a mod a player may not refuse, by capability id; unset = all of them may. {@link CompatState#barred} answers for a world. */
    public final @Nullable FieldValue<CompatContext, KeySet> requiredRules;
    /** A client that neither plays by {@link #requiredRules} itself nor has a mod for them is kept out too, not only a refusing one. */
    public final @Nullable FieldValue<CompatContext, Boolean> requiresMod;
    /** What the app says the player is in, sent with each want for the mod to pick looks by. */
    public final @Nullable FieldValue<CompatContext, ModContext> modContext;
    /** Narrates each mod send in the player's chat. */
    public final @Nullable FieldValue<CompatContext, Boolean> modDebug;

    private CompatConfig(Builder b) {
        disabledPoses = b.disabledPoses;
        suppressSwim = b.suppressSwim;
        swimTag = b.swimTag;
        suppressSprint = b.suppressSprint;
        blindnessGateTicks = b.blindnessGateTicks;
        restrictMovement = b.restrictMovement;
        setbackMomentum = b.setbackMomentum;
        setbackClearance = b.setbackClearance;
        setbackRefusedBreak = b.setbackRefusedBreak;
        legacyHitbox = b.legacyHitbox;
        attackHitboxMargin = b.attackHitboxMargin;
        playerBox = b.playerBox;
        disableOffhand = b.disableOffhand;
        disableRecipeBook = b.disableRecipeBook;
        serverPlaceSound = b.serverPlaceSound;
        restrictSprintSneak = b.restrictSprintSneak;
        restrictSprintUse = b.restrictSprintUse;
        resetSprintOnSpawn = b.resetSprintOnSpawn;
        restrictSwimSpeed = b.restrictSwimSpeed;
        swimFactor = b.swimFactor;
        swimVerticalFactor = b.swimVerticalFactor;
        attackReach = b.attackReach;
        blockPlaceReach = b.blockPlaceReach;
        legacyFluids = b.legacyFluids;
        disableElytraFlight = b.disableElytraFlight;
        hookPredictionEscort = b.hookPredictionEscort;
        oldFlight = b.oldFlight;
        leftClickItemUsage = b.leftClickItemUsage;
        miningItemUsage = b.miningItemUsage;
        removeMissPenalty = b.removeMissPenalty;
        disableAutoSneak = b.disableAutoSneak;
        oldPhysics = b.oldPhysics;
        oldMomentum = b.oldMomentum;
        disableBedBounce = b.disableBedBounce;
        disableHoneyPhysics = b.disableHoneyPhysics;
        disableBubbleColumn = b.disableBubbleColumn;
        oldInput = b.oldInput;
        oldSprint = b.oldSprint;
        oldJump = b.oldJump;
        oldFriction = b.oldFriction;
        oldClimbing = b.oldClimbing;
        oldCollision = b.oldCollision;
        oldSneakEdge = b.oldSneakEdge;
        oldSlime = b.oldSlime;
        oldSoulSand = b.oldSoulSand;
        oldMovePackets = b.oldMovePackets;
        oldBlockShapes = b.oldBlockShapes;
        disableEntityPush = b.disableEntityPush;
        oldPlacement = b.oldPlacement;
        legacySelfPlace = b.legacySelfPlace;
        removeAttackCooldown = b.removeAttackCooldown;
        suppressThrowSwing = b.suppressThrowSwing;
        suppressUseSwing = b.suppressUseSwing;
        fistRayHits = b.fistRayHits;
        swordBlockingPose = b.swordBlockingPose;
        removeUseCooldowns = b.removeUseCooldowns;
        legacyAttack = b.legacyAttack;
        legacyItemUse = b.legacyItemUse;
        fullscreenHold = b.fullscreenHold;
        suppressDropSwing = b.suppressDropSwing;
        suppressEntityUseSwing = b.suppressEntityUseSwing;
        oldDrop = b.oldDrop;
        legacyInterpolation = b.legacyInterpolation;
        legacyCrits = b.legacyCrits;
        legacyFireCharge = b.legacyFireCharge;
        oldMining = b.oldMining;
        disableModernUses = b.disableModernUses;
        nativeImpactParticles = b.nativeImpactParticles;
        zeroCounts = b.zeroCounts;
        nativeExplosionPush = b.nativeExplosionPush;
        nativeShortVelocity = b.nativeShortVelocity;
        modCapabilities = b.modCapabilities;
        modOrder = b.modOrder;
        modValues = b.modValues;
        modChoices = b.modChoices;
        requiredRules = b.requiredRules;
        requiresMod = b.requiresMod;
        modContext = b.modContext;
        modDebug = b.modDebug;
    }

    /** The two wire-drivable sprint gates, on every client. {@code FOOD} clamps outgoing food to 6 (a 3-shank HUD,
     *  server food untouched) and ends a running sprint everywhere; {@code BLINDNESS} keeps a hidden effect (near
     *  fog), which ends a sprint on a modern client but only refuses a new one on 1.8. */
    public enum SprintGate { FOOD, BLINDNESS }

    /** What a compat knob resolves against: the player the policy applies to. */
    public record CompatContext(@Nullable Entity subject) implements SubjectContext {}

    public @Nullable Set<EntityPose> disabledPoses(CompatContext ctx) { return FieldValue.resolve(disabledPoses, ctx); }
    public @Nullable SprintGate suppressSwim(CompatContext ctx) { return FieldValue.resolve(suppressSwim, ctx); }
    public @Nullable Boolean swimTag(CompatContext ctx) { return FieldValue.resolve(swimTag, ctx); }
    public @Nullable SprintGate suppressSprint(CompatContext ctx) { return FieldValue.resolve(suppressSprint, ctx); }
    public @Nullable Integer blindnessGateTicks(CompatContext ctx) { return FieldValue.resolve(blindnessGateTicks, ctx); }
    public @Nullable Boolean restrictMovement(CompatContext ctx) { return FieldValue.resolve(restrictMovement, ctx); }
    public @Nullable Boolean setbackMomentum(CompatContext ctx) { return FieldValue.resolve(setbackMomentum, ctx); }
    public @Nullable Double setbackClearance(CompatContext ctx) { return FieldValue.resolve(setbackClearance, ctx); }
    public @Nullable Boolean setbackRefusedBreak(CompatContext ctx) { return FieldValue.resolve(setbackRefusedBreak, ctx); }
    public @Nullable Boolean legacyHitbox(CompatContext ctx) { return FieldValue.resolve(legacyHitbox, ctx); }
    public @Nullable Float attackHitboxMargin(CompatContext ctx) { return FieldValue.resolve(attackHitboxMargin, ctx); }
    public @Nullable PlayerBox playerBox(CompatContext ctx) { return FieldValue.resolve(playerBox, ctx); }
    public @Nullable Boolean disableOffhand(CompatContext ctx) { return FieldValue.resolve(disableOffhand, ctx); }
    public @Nullable Boolean disableRecipeBook(CompatContext ctx) { return FieldValue.resolve(disableRecipeBook, ctx); }
    public @Nullable Boolean serverPlaceSound(CompatContext ctx) { return FieldValue.resolve(serverPlaceSound, ctx); }
    public @Nullable Boolean restrictSprintSneak(CompatContext ctx) { return FieldValue.resolve(restrictSprintSneak, ctx); }
    public @Nullable Boolean restrictSprintUse(CompatContext ctx) { return FieldValue.resolve(restrictSprintUse, ctx); }
    public @Nullable Boolean resetSprintOnSpawn(CompatContext ctx) { return FieldValue.resolve(resetSprintOnSpawn, ctx); }
    public @Nullable Boolean restrictSwimSpeed(CompatContext ctx) { return FieldValue.resolve(restrictSwimSpeed, ctx); }
    public @Nullable Double swimFactor(CompatContext ctx) { return FieldValue.resolve(swimFactor, ctx); }
    public @Nullable Double swimVerticalFactor(CompatContext ctx) { return FieldValue.resolve(swimVerticalFactor, ctx); }
    public @Nullable Float attackReach(CompatContext ctx) { return FieldValue.resolve(attackReach, ctx); }
    public @Nullable Double blockPlaceReach(CompatContext ctx) { return FieldValue.resolve(blockPlaceReach, ctx); }
    public @Nullable Boolean oldPlacement(CompatContext ctx) { return FieldValue.resolve(oldPlacement, ctx); }
    public @Nullable Boolean legacySelfPlace(CompatContext ctx) { return FieldValue.resolve(legacySelfPlace, ctx); }
    public @Nullable Boolean removeAttackCooldown(CompatContext ctx) { return FieldValue.resolve(removeAttackCooldown, ctx); }
    public @Nullable Boolean suppressThrowSwing(CompatContext ctx) { return FieldValue.resolve(suppressThrowSwing, ctx); }
    public @Nullable Boolean suppressUseSwing(CompatContext ctx) { return FieldValue.resolve(suppressUseSwing, ctx); }
    public @Nullable Boolean fistRayHits(CompatContext ctx) { return FieldValue.resolve(fistRayHits, ctx); }
    public @Nullable Boolean swordBlockingPose(CompatContext ctx) { return FieldValue.resolve(swordBlockingPose, ctx); }
    public @Nullable Boolean removeUseCooldowns(CompatContext ctx) { return FieldValue.resolve(removeUseCooldowns, ctx); }
    public @Nullable Boolean legacyFluids(CompatContext ctx) { return FieldValue.resolve(legacyFluids, ctx); }
    public @Nullable Boolean disableElytraFlight(CompatContext ctx) { return FieldValue.resolve(disableElytraFlight, ctx); }
    public @Nullable Boolean hookPredictionEscort(CompatContext ctx) { return FieldValue.resolve(hookPredictionEscort, ctx); }
    public @Nullable Boolean oldFlight(CompatContext ctx) { return FieldValue.resolve(oldFlight, ctx); }
    public @Nullable Boolean leftClickItemUsage(CompatContext ctx) { return FieldValue.resolve(leftClickItemUsage, ctx); }
    public @Nullable Boolean miningItemUsage(CompatContext ctx) { return FieldValue.resolve(miningItemUsage, ctx); }
    public @Nullable Boolean removeMissPenalty(CompatContext ctx) { return FieldValue.resolve(removeMissPenalty, ctx); }
    public @Nullable Boolean disableAutoSneak(CompatContext ctx) { return FieldValue.resolve(disableAutoSneak, ctx); }
    public @Nullable Boolean oldPhysics(CompatContext ctx) { return FieldValue.resolve(oldPhysics, ctx); }
    public @Nullable Boolean oldMomentum(CompatContext ctx) { return FieldValue.resolve(oldMomentum, ctx); }
    public @Nullable Boolean disableBedBounce(CompatContext ctx) { return FieldValue.resolve(disableBedBounce, ctx); }
    public @Nullable Boolean disableHoneyPhysics(CompatContext ctx) { return FieldValue.resolve(disableHoneyPhysics, ctx); }
    public @Nullable Boolean disableBubbleColumn(CompatContext ctx) { return FieldValue.resolve(disableBubbleColumn, ctx); }
    public @Nullable Boolean oldInput(CompatContext ctx) { return FieldValue.resolve(oldInput, ctx); }
    public @Nullable Boolean oldSprint(CompatContext ctx) { return FieldValue.resolve(oldSprint, ctx); }
    public @Nullable Boolean oldJump(CompatContext ctx) { return FieldValue.resolve(oldJump, ctx); }
    public @Nullable Boolean oldFriction(CompatContext ctx) { return FieldValue.resolve(oldFriction, ctx); }
    public @Nullable Boolean oldClimbing(CompatContext ctx) { return FieldValue.resolve(oldClimbing, ctx); }
    public @Nullable Boolean oldCollision(CompatContext ctx) { return FieldValue.resolve(oldCollision, ctx); }
    public @Nullable Boolean oldSneakEdge(CompatContext ctx) { return FieldValue.resolve(oldSneakEdge, ctx); }
    public @Nullable Boolean oldSlime(CompatContext ctx) { return FieldValue.resolve(oldSlime, ctx); }
    public @Nullable Boolean oldSoulSand(CompatContext ctx) { return FieldValue.resolve(oldSoulSand, ctx); }
    public @Nullable Boolean oldMovePackets(CompatContext ctx) { return FieldValue.resolve(oldMovePackets, ctx); }
    public @Nullable Boolean oldBlockShapes(CompatContext ctx) { return FieldValue.resolve(oldBlockShapes, ctx); }
    public @Nullable Boolean disableEntityPush(CompatContext ctx) { return FieldValue.resolve(disableEntityPush, ctx); }
    public @Nullable Boolean legacyAttack(CompatContext ctx) { return FieldValue.resolve(legacyAttack, ctx); }
    public @Nullable Boolean legacyItemUse(CompatContext ctx) { return FieldValue.resolve(legacyItemUse, ctx); }
    public @Nullable Boolean fullscreenHold(CompatContext ctx) { return FieldValue.resolve(fullscreenHold, ctx); }
    public @Nullable Boolean suppressDropSwing(CompatContext ctx) { return FieldValue.resolve(suppressDropSwing, ctx); }
    public @Nullable Boolean suppressEntityUseSwing(CompatContext ctx) { return FieldValue.resolve(suppressEntityUseSwing, ctx); }
    public @Nullable Boolean legacyInterpolation(CompatContext ctx) { return FieldValue.resolve(legacyInterpolation, ctx); }
    public @Nullable Boolean oldDrop(CompatContext ctx) { return FieldValue.resolve(oldDrop, ctx); }
    public @Nullable Boolean legacyCrits(CompatContext ctx) { return FieldValue.resolve(legacyCrits, ctx); }
    public @Nullable Boolean legacyFireCharge(CompatContext ctx) { return FieldValue.resolve(legacyFireCharge, ctx); }
    public @Nullable Boolean oldMining(CompatContext ctx) { return FieldValue.resolve(oldMining, ctx); }
    public @Nullable Boolean disableModernUses(CompatContext ctx) { return FieldValue.resolve(disableModernUses, ctx); }
    public @Nullable Boolean nativeImpactParticles(CompatContext ctx) { return FieldValue.resolve(nativeImpactParticles, ctx); }
    public @Nullable Boolean zeroCounts(CompatContext ctx) { return FieldValue.resolve(zeroCounts, ctx); }
    public @Nullable Boolean nativeExplosionPush(CompatContext ctx) { return FieldValue.resolve(nativeExplosionPush, ctx); }
    public @Nullable Boolean nativeShortVelocity(CompatContext ctx) { return FieldValue.resolve(nativeShortVelocity, ctx); }
    public @Nullable Set<Capability> modCapabilities(CompatContext ctx) { return FieldValue.resolve(modCapabilities, ctx); }
    public @Nullable Map<Capability, List<String>> modOrder(CompatContext ctx) { return FieldValue.resolve(modOrder, ctx); }
    public @Nullable Map<Capability, Map<String, Double>> modValues(CompatContext ctx) { return FieldValue.resolve(modValues, ctx); }
    public @Nullable Map<Capability, Map<String, List<Double>>> modChoices(CompatContext ctx) { return FieldValue.resolve(modChoices, ctx); }
    public @Nullable KeySet requiredRules(CompatContext ctx) { return FieldValue.resolve(requiredRules, ctx); }
    public @Nullable Boolean requiresMod(CompatContext ctx) { return FieldValue.resolve(requiresMod, ctx); }
    public @Nullable ModContext modContext(CompatContext ctx) { return FieldValue.resolve(modContext, ctx); }
    public @Nullable Boolean modDebug(CompatContext ctx) { return FieldValue.resolve(modDebug, ctx); }


    /**
     * This config as it applies to a client speaking {@code protocol}: a knob whose {@link CompatCatalog} range does
     * not cover it reads unset. Most knobs are ANY - they are an era's mechanics, not a client's rendering.
     */
    public CompatConfig scopedTo(int protocol) {
        Builder b = null;
        for (var entry : CompatConfigBuilderBase.KNOBS.entrySet()) {
            if (entry.getValue().get().apply(this) == null || CompatCatalog.applies(entry.getKey()).covers(protocol)) continue;
            if (b == null) b = toBuilder();
            entry.getValue().set().accept(b, null);
        }
        return b == null ? this : b.build();
    }

    public Builder toBuilder() { return new Builder(this); }

    public static Builder builder() { return builder(null); }
    public static Builder builder(@Nullable CompatConfig base) { return base != null ? new Builder(base) : new Builder(); }

    /** Sets are defensively copied. */
    public static final class Builder extends CompatConfigBuilderBase<Builder> {

        @Override protected Builder self() { return this; }


        Builder() {}

        Builder(CompatConfig c) { super(c); }

        public Builder disabledPoses(EntityPose... poses) { return disabledPoses(Set.of(poses)); }
        public Builder modCapabilities(Capability... capabilities) { return modCapabilities(Set.of(capabilities)); }

        public CompatConfig build() { return new CompatConfig(this); }
    }
}
