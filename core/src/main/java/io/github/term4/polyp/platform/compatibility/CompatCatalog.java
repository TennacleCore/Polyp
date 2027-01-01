package io.github.term4.polyp.platform.compatibility;

import io.github.term4.polyp.tracking.ClientRange;
import io.github.term4.polyp.tracking.ClientVersion;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Every compat knob and the clients it applies to. Most are ANY on purpose: they emulate an era's MECHANICS on the
 * server, so a modern client on a 1.8 preset takes them like everyone else - the note says which era a knob speaks
 * for. The narrowed ones are the knobs whose effect is a client's own rendering or prediction. A component stamp's own
 * version floor is on its {@link Lever}, since a mod may reach the clients below it.
 */
public final class CompatCatalog {

    /** One knob: its config name, the clients it can act on, and the era it speaks for. */
    public record Knob(@NotNull String name, @NotNull ClientRange applies, @NotNull String note) {}

    private static final Map<String, Knob> BY_NAME = new LinkedHashMap<>();

    private static void add(String name, ClientRange applies, String note) {
        BY_NAME.put(name, new Knob(name, applies, note));
    }

    static {
        // client-shaped: what the CLIENT draws or predicts, so off-era clients cannot take them
        add("disabledPoses", ClientRange.MODERN, "poses are a 1.9+ concept; 1.8 has none to disable");
        add("suppressSwim", ClientRange.MODERN, "the swim pose a 1.8 client never enters");
        add("swimTag", ClientRange.from(ClientVersion.SWIMMABLE_TAG_PROTOCOL), "the swimmable fluid tag, read from 26.4");
        add("restrictSwimSpeed", ClientRange.MODERN, "dampens the 1.9+ swim sprint; 1.8 never had it");
        add("swimFactor", ClientRange.MODERN, "with restrictSwimSpeed");
        add("swimVerticalFactor", ClientRange.MODERN, "with restrictSwimSpeed");
        add("attackHitboxMargin", ClientRange.MODERN, "the melee box margin; the server pads by it from 1.9, the attack_range stamp needs 1.21.11");
        add("fistRayHits", ClientRange.MODERN, "the empty-hand half of the stamped attack box");
        add("suppressThrowSwing", ClientRange.MODERN, "the throw's arm swing; the reskin needs 1.21.2");
        add("suppressUseSwing", ClientRange.from(ClientVersion.OWN_USE_SWING_PROTOCOL_MAX + 1), "an older client sends its own swing for a use");
        add("swordBlockingPose", ClientRange.MODERN, "1.8 blocks natively; the blocks_attacks stamp needs 1.21.5");
        add("disableElytraFlight", ClientRange.MODERN, "the glider strip; a 1.8 client cannot glide");
        add("legacyAttack", ClientRange.MODERN, "a modern client attacks before it swings, and ignores a Knockback sword's slowdown");
        add("fullscreenHold", ClientRange.MODERN, "a modern client lets go of what was held when the window changes");
        add("legacyItemUse", ClientRange.MODERN, "a modern client keeps its use while the item stays the same, and ends it when the server says so");
        add("suppressDropSwing", ClientRange.MODERN, "1.8 sends a drop without a swing");
        add("suppressEntityUseSwing", ClientRange.MODERN, "1.8 right-clicks an entity without a swing");
        add("legacyInterpolation", ClientRange.MODERN, "where a modern client shows other bodies between packets");
        add("oldDrop", ClientRange.MODERN, "a modern client takes a dropped item out of its own hand");
        add("legacyFireCharge", ClientRange.MODERN, "a modern client shows its fire charge's fire before the server's");
        add("legacyCrits", ClientRange.MODERN, "a modern client draws no crit on a sprint, and no Sharpness sparkles of its own");
        add("oldMining", ClientRange.MODERN, "block hardness and tool speed; a 1.8 client has its own (client mod)");
        add("disableModernUses", ClientRange.MODERN, "right clicks 1.8 has no use for, which a modern client shows before the answer");
        add("removeUseCooldowns", ClientRange.MODERN, "strips the cooldown a modern client gives itself; 1.8 has none");
        add("blockPlaceReach", ClientRange.MODERN, "only a modern survival client can sneak-bridge past 1.8 reach");
        add("legacySelfPlace", ClientRange.LEGACY, "stairs into a legacy placer's own body, as on Paper; nothing else lands there");

        // server-shaped: an era's mechanics, applied to every client on the scope
        add("legacyHitbox", ClientRange.ANY, "1.8 server hitbox/eye, no crouch shrink - the server's model, for every client");
        add("playerBox", ClientRange.ANY, "the server's box and eye; a client shows them only through its mod");
        add("restrictMovement", ClientRange.ANY, "the movement enforcer as a whole");
        add("setbackMomentum", ClientRange.ANY, "with restrictMovement");
        add("setbackClearance", ClientRange.ANY, "with restrictMovement");
        add("setbackRefusedBreak", ClientRange.ANY, "with restrictMovement");
        add("disableOffhand", ClientRange.ANY, "no offhand, 1.8 mechanics for everyone");
        add("serverPlaceSound", ClientRange.MODERN, "a 1.8 client never plays its own place sound; only a mod can wait for the server's");
        add("disableRecipeBook", ClientRange.MODERN, "the recipe book came in 1.12; only a mod hides it");
        add("restrictSprintSneak", ClientRange.ANY, "1.8 sprint rules");
        add("restrictSprintUse", ClientRange.ANY, "1.8 sprint rules");
        add("resetSprintOnSpawn", ClientRange.ANY, "1.8 clears sprint on respawn");
        add("suppressSprint", ClientRange.ANY, "the food and blindness gates exist on every client");
        add("blindnessGateTicks", ClientRange.ANY, "the BLINDNESS gate's refresh, with suppressSwim or suppressSprint");
        add("attackReach", ClientRange.ANY, "the server's reach, not the client's view of it");
        add("oldPlacement", ClientRange.ANY, "1.8 placement rules, server-side");
        add("removeAttackCooldown", ClientRange.ANY, "1.8 combat for everyone - a modern client on this preset loses the cooldown too");
        add("legacyFluids", ClientRange.ANY, "1.8 fluid movement, server-side");
        add("hookPredictionEscort", ClientRange.ANY, "the hook's own prediction escort");
        add("oldFlight", ClientRange.ANY, "1.8 flight, server-side");
        add("leftClickItemUsage", ClientRange.ANY, "item use while mining: 1.7, or a mod");
        add("miningItemUsage", ClientRange.ANY, "mining while using an item: 1.7, or a mod");
        add("removeMissPenalty", ClientRange.ANY, "no wait after a swing at nothing: 1.7, or a mod");
        add("disableAutoSneak", ClientRange.ANY, "no 1.9+ auto-sneak, server-side");
        add("oldPhysics", ClientRange.ANY, "1.8 physics, server-side");
        add("oldMomentum", ClientRange.ANY, "1.8 momentum, server-side");
        add("disableBedBounce", ClientRange.ANY, "no 1.9+ bed bounce");
        add("disableHoneyPhysics", ClientRange.ANY, "no honey slowdown");
        add("disableBubbleColumn", ClientRange.ANY, "no bubble columns");
        add("oldInput", ClientRange.MODERN, "key strengths; a 1.8 client has its own (client mod)");
        add("oldSprint", ClientRange.MODERN, "sprint starts and stops; a 1.8 client has its own (client mod)");
        add("oldJump", ClientRange.MODERN, "jumps; a 1.8 client has its own (client mod)");
        add("oldFriction", ClientRange.MODERN, "ground and air speed; a 1.8 client has its own (client mod)");
        add("oldClimbing", ClientRange.MODERN, "ladders and vines; a 1.8 client has its own (client mod)");
        add("oldCollision", ClientRange.MODERN, "collision order, stepping, cobwebs; a 1.8 client has its own (client mod)");
        add("oldSneakEdge", ClientRange.MODERN, "where sneaking holds you; a 1.8 client has its own (client mod)");
        add("oldSlime", ClientRange.MODERN, "slime blocks; a 1.8 client has its own (client mod)");
        add("oldSoulSand", ClientRange.MODERN, "soul sand; a 1.8 client has its own (client mod)");
        add("oldMovePackets", ClientRange.MODERN, "when a movement packet is sent; a 1.8 client has its own (client mod)");
        add("oldBlockShapes", ClientRange.MODERN, "block shapes; a 1.8 client has its own (client mod)");
        add("disableEntityPush", ClientRange.ANY, "no entity push");

        add("nativeImpactParticles", ClientRange.MODERN, "snowballs and eggs breaking; a 1.8 client draws its own (client mod)");
        add("zeroCounts", ClientRange.MODERN, "a stack of zero; a 1.8 client shows it through the bridge (client mod)");

        // the mod handshake decides these, not the protocol
        add("nativeExplosionPush", ClientRange.ANY, "gated by the mod handshake, not the client's version");
        add("nativeShortVelocity", ClientRange.ANY, "gated by the mod handshake, not the client's version");
        add("modCapabilities", ClientRange.ANY, "gated by the mod handshake, not the client's version");
        add("modOrder", ClientRange.ANY, "gated by the mod handshake, not the client's version");
        add("modValues", ClientRange.ANY, "gated by the mod handshake, not the client's version");
        add("modChoices", ClientRange.ANY, "gated by the mod handshake, not the client's version");
        add("requiredRules", ClientRange.ANY, "rules a player may not turn off in their mod");
        add("requiresMod", ClientRange.ANY, "keeps out a modern client with no mod for the required rules");
        add("modContext", ClientRange.ANY, "gated by the mod handshake, not the client's version");
        add("modDebug", ClientRange.ANY, "gated by the mod handshake, not the client's version");
    }

    private CompatCatalog() {}

    public static @NotNull List<Knob> knobs() {
        return List.copyOf(BY_NAME.values());
    }

    public static @Nullable Knob of(@NotNull String name) {
        return BY_NAME.get(name);
    }

    /** Where {@code name} may act; an unlisted knob is {@link ClientRange#ANY}, so a new one is never silently gated off. */
    public static @NotNull ClientRange applies(@NotNull String name) {
        Knob knob = BY_NAME.get(name);
        return knob != null ? knob.applies() : ClientRange.ANY;
    }

    /** One line per knob: {@code name  range  note}. */
    public static @NotNull List<String> describe() {
        return BY_NAME.values().stream().map(k -> k.name() + "  [" + k.applies() + "]  " + k.note()).toList();
    }
}
