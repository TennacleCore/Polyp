package io.github.term4.polyp.platform.clientmods;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Something a client mod can take over from the server, named in Polyp's words; each {@link ClientMod} maps it to
 * its own wire. A system asks {@link ClientModState#defers}, never which mod a client runs.
 */
public final class Capability {

    public enum Kind {
        /** Turned on or off per player by the server. */
        SWITCH,
        /** Always on while the mod is present; nothing is sent. */
        TRAIT,
        /** Changes how packets are encoded: only from a client that advertised the decoder. */
        WIRE
    }

    private static final Map<String, Capability> REGISTRY = new ConcurrentHashMap<>();

    // Animatium offers these
    public static final Capability MISS_PENALTY = register("miss_penalty", Kind.SWITCH);
    public static final Capability LEFT_CLICK_ITEM_USE = register("left_click_item_use", Kind.SWITCH);
    public static final Capability MINING_ITEM_USE = register("mining_item_use", Kind.SWITCH);
    /** The 1.8 0.1 target border on the client's pick. */
    public static final Capability PICK_MARGIN = register("pick_margin", Kind.SWITCH);
    /** Every player's standing box and eye. Numbers: {@code width}, {@code height}, {@code eye}. */
    public static final Capability PLAYER_BOX = register("player_box", Kind.SWITCH);
    /** The real crouch box shrinks too, so it moves the client's pick eye. */
    public static final Capability LEGACY_SNEAK_HEIGHT = register("legacy_sneak_height", Kind.SWITCH);
    public static final Capability CLIENTSIDE_ENTITIES = register("clientside_entities", Kind.SWITCH);
    public static final Capability SPRINT_ITEM_USE = register("sprint_item_use", Kind.SWITCH);
    public static final Capability SPRINT_SNEAK = register("sprint_sneak", Kind.SWITCH);
    /** 1.8 swing and use animations, keyed off the real item. */
    public static final Capability LEGACY_ANIMATIONS = register("legacy_animations", Kind.TRAIT);

    // no mod offers these yet: our own mod's list (docs/client-mod.md)
    public static final Capability SWIM_POSE_OFF = register("swim_pose_off", Kind.SWITCH);
    public static final Capability CRAWL_POSE_OFF = register("crawl_pose_off", Kind.SWITCH);
    public static final Capability GLIDE_POSE_OFF = register("glide_pose_off", Kind.SWITCH);
    public static final Capability LEGACY_FLUIDS = register("legacy_fluids", Kind.SWITCH);
    public static final Capability GLIDE_OFF = register("glide_off", Kind.SWITCH);
    public static final Capability LEGACY_FLIGHT = register("legacy_flight", Kind.SWITCH);
    public static final Capability OFFHAND_OFF = register("offhand_off", Kind.SWITCH);
    public static final Capability RECIPE_BOOK_OFF = register("recipe_book_off", Kind.SWITCH);
    public static final Capability AUTO_SNEAK_OFF = register("auto_sneak_off", Kind.SWITCH);
    public static final Capability LEGACY_MOMENTUM = register("legacy_momentum", Kind.SWITCH);
    public static final Capability ENTITY_PUSH_OFF = register("entity_push_off", Kind.SWITCH);
    public static final Capability LEGACY_PLACEMENT = register("legacy_placement", Kind.SWITCH);
    public static final Capability BED_BOUNCE_OFF = register("bed_bounce_off", Kind.SWITCH);
    public static final Capability HONEY_OFF = register("honey_off", Kind.SWITCH);
    public static final Capability BUBBLE_COLUMN_OFF = register("bubble_column_off", Kind.SWITCH);
    /** Every velocity as 1.8 shorts on the mod's channel for it, in place of {@code SET_ENTITY_MOTION}. */
    public static final Capability VELOCITY_SHORTS = register("velocity_shorts", Kind.WIRE);
    /** Breaks a snowball or an egg on a block itself, as a 1.8 client does. */
    public static final Capability IMPACT_PARTICLES = register("impact_particles", Kind.SWITCH);
    /** No arm swing on a throw, with the real item in hand. */
    public static final Capability THROW_SWING_OFF = register("throw_swing_off", Kind.SWITCH);
    public static final Capability SPRINT_OFF = register("sprint_off", Kind.SWITCH);
    /** Health, hunger and armor bars hidden in survival: what game mode -1 does to a 1.8 client. */
    public static final Capability HUD_BARS_OFF = register("hud_bars_off", Kind.SWITCH);
    /** 1.8 fishing hook buoyancy, predicted. */
    public static final Capability LEGACY_HOOK_PHYSICS = register("legacy_hook_physics", Kind.SWITCH);
    /** Its own crits by 1.8's rule, a sprint no bar to them, and Sharpness sparkles. */
    public static final Capability LEGACY_CRITS = register("legacy_crits", Kind.SWITCH);
    public static final Capability LEGACY_FIRE_CHARGE = register("legacy_fire_charge", Kind.SWITCH);
    /** Swings, then attacks, and a Knockback sword slows its holder without a sprint. */
    public static final Capability LEGACY_ATTACK = register("legacy_attack", Kind.SWITCH);
    /** Armor used from the hand only fills an empty slot. */
    public static final Capability ARMOR_SWAP_OFF = register("armor_swap_off", Kind.SWITCH);
    /** No attack indicator at the crosshair or hotbar, whatever the player's option. */
    public static final Capability ATTACK_INDICATOR_OFF = register("attack_indicator_off", Kind.SWITCH);
    public static final Capability DROP_SWING_OFF = register("drop_swing_off", Kind.SWITCH);
    /** A right click on an entity; lighting a creeper still swings. */
    public static final Capability ENTITY_USE_SWING_OFF = register("entity_use_swing_off", Kind.SWITCH);
    /** Other bodies glide to each packet's place in 3 equal steps. Numbers: {@code steps}, and {@code grid} (32 rounds as a 1.8 wire does, 0 is exact). */
    public static final Capability LEGACY_INTERPOLATION = register("legacy_interpolation", Kind.SWITCH);
    /** A dropped item leaves the hand when the server says so. */
    public static final Capability LEGACY_DROP = register("legacy_drop", Kind.SWITCH);
    /** Any rewrite of the stack in use ends the use, and the server's flag about it is ignored. */
    public static final Capability LEGACY_ITEM_USE = register("legacy_item_use", Kind.SWITCH);
    /** What was held through a fullscreen toggle stays held until pressed again. */
    public static final Capability FULLSCREEN_HOLD = register("fullscreen_hold", Kind.SWITCH);
    /** Steps the keys as 1.8: sneaking and item use slow by {@code sneak} and {@code item_use}. */
    public static final Capability LEGACY_INPUT = register("legacy_input", Kind.SWITCH);
    /** Only a wall or letting go ends a sprint, and any wall does. */
    public static final Capability LEGACY_SPRINT = register("legacy_sprint", Kind.SWITCH);
    public static final Capability LEGACY_JUMP = register("legacy_jump", Kind.SWITCH);
    /** Ground and air speed by the block 1.8 reads. */
    public static final Capability LEGACY_FRICTION = register("legacy_friction", Kind.SWITCH);
    public static final Capability LEGACY_CLIMBING = register("legacy_climbing", Kind.SWITCH);
    /** X before Z, two steps up tried, boxes that meet exactly, cobwebs. */
    public static final Capability LEGACY_COLLISION = register("legacy_collision", Kind.SWITCH);
    /** Sneaking holds at a drop of {@code drop}, a block in 1.8. */
    public static final Capability SNEAK_EDGE = register("sneak_edge", Kind.SWITCH);
    public static final Capability LEGACY_SLIME = register("legacy_slime", Kind.SWITCH);
    public static final Capability LEGACY_SOUL_SAND = register("legacy_soul_sand", Kind.SWITCH);
    /** Sends a position after {@code distance} blocks, and the ticks between as 1.8 does. */
    public static final Capability LEGACY_MOVE_PACKETS = register("legacy_move_packets", Kind.SWITCH);
    /** 1.8 collision and aim shapes where they differ: ladders, panes, anvils, farmland. */
    public static final Capability LEGACY_BLOCKS = register("legacy_blocks", Kind.SWITCH);
    /** Tools and blocks by 1.8's numbers; wear does not start a dig over. */
    public static final Capability LEGACY_MINING = register("legacy_mining", Kind.SWITCH);
    /** Predicts none of the right clicks 1.8 had no use for: stripping, paths, mud, carving, emptying a pot, turning redstone. */
    public static final Capability MODERN_USES_OFF = register("modern_uses_off", Kind.SWITCH);
    /** Predicts no water inside a block: a bucket pours beside it. */
    public static final Capability WATERLOGGING_OFF = register("waterlogging_off", Kind.SWITCH);
    /** Predicts 1.8's chest pairing: the chest placed turns the one beside it. */
    public static final Capability LEGACY_CHESTS = register("legacy_chests", Kind.SWITCH);
    /** Predicts 1.8's rails: turned to the rails beside it, not to the look. */
    public static final Capability LEGACY_RAILS = register("legacy_rails", Kind.SWITCH);
    /** Predicts 1.8's pistons, dispensers and droppers: up or down by where the player stands. */
    public static final Capability LEGACY_FACING = register("legacy_facing", Kind.SWITCH);
    /** Predicts what 1.8 hangs a torch, ladder, button, lever, hook, sign, head or vine on. */
    public static final Capability LEGACY_ATTACH = register("legacy_attach", Kind.SWITCH);
    /** Predicts 1.8's refusals of a bed, trapdoor, fence gate or pumpkin with nothing to stand on. */
    public static final Capability LEGACY_GROUND = register("legacy_ground", Kind.SWITCH);
    /** An explosion's own push as 1.8's three floats, in place of {@code ADD_ENTITY_MOTION}. */
    public static final Capability EXPLOSION_PUSH = register("explosion_push", Kind.WIRE);
    /** Draws the count a stack carries as {@code viabridge:legacy_count}, a 0 in red. */
    public static final Capability ZERO_COUNTS = register("zero_counts", Kind.SWITCH);
    /** Plays nothing of its own when it places a block: the server's place sound is the one it hears. */
    public static final Capability SERVER_PLACE_SOUND = register("server_place_sound", Kind.SWITCH);
    /** The sword block pose for clients without {@code blocks_attacks} (before 1.21.5). */
    public static final Capability SWORD_BLOCK_POSE = register("sword_block_pose", Kind.SWITCH);

    private final String id;
    private final Kind kind;

    private Capability(String id, Kind kind) {
        this.id = id;
        this.kind = kind;
    }

    /** Idempotent for the same kind. */
    public static @NotNull Capability register(@NotNull String id, @NotNull Kind kind) {
        Capability c = REGISTRY.computeIfAbsent(id, k -> new Capability(k, kind));
        if (c.kind != kind) throw new IllegalArgumentException(id + " is already a " + c.kind);
        return c;
    }

    public static @Nullable Capability byId(@NotNull String id) { return REGISTRY.get(id); }

    public static @NotNull Collection<Capability> all() { return List.copyOf(REGISTRY.values()); }

    public @NotNull String id() { return id; }

    public @NotNull Kind kind() { return kind; }

    @Override public String toString() { return id; }
}
