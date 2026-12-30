package io.github.term4.polyp.tracking;

import io.github.term4.polyp.platform.clientmods.Capability;
import io.github.term4.polyp.platform.clientmods.ClientModState;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/**
 * Something a client does by itself: every version in {@code versions}, and any other whose mod took
 * {@code capability}. Ask {@link ClientInfoTracker#has}.
 */
public record ClientFact(@NotNull ClientRange versions, @Nullable Capability capability) {

    /** Draws a projectile's impact particles: 1.8's onImpact is not gated on the server. */
    public static final ClientFact IMPACT_PARTICLES = new ClientFact(ClientRange.LEGACY, Capability.IMPACT_PARTICLES);
    /** Moves a fishing hook through water as 1.8 does; a client without it runs 26.1's. */
    public static final ClientFact LEGACY_HOOK = new ClientFact(ClientRange.LEGACY, Capability.LEGACY_HOOK_PHYSICS);
    /** Crouches to 1.54, not 1.27. */
    public static final ClientFact LEGACY_SNEAK_EYE = new ClientFact(ClientRange.LEGACY, Capability.LEGACY_SNEAK_HEIGHT);
    /** Checks a block against itself before it sends the placement; one a modern client would refuse may land. */
    public static final ClientFact LEGACY_PLACEMENT = new ClientFact(ClientRange.LEGACY, Capability.LEGACY_PLACEMENT);
    /** Ends its use when the stack in use is sent again, and at no flag of the server's. */
    public static final ClientFact LEGACY_ITEM_USE = new ClientFact(ClientRange.LEGACY, Capability.LEGACY_ITEM_USE);
    /** Keeps a dropped item in the hand until the server takes it. */
    public static final ClientFact LEGACY_DROP = new ClientFact(ClientRange.LEGACY, Capability.LEGACY_DROP);
    /** Collides with 1.8's block shapes. */
    public static final ClientFact LEGACY_SHAPES = new ClientFact(ClientRange.LEGACY, Capability.LEGACY_BLOCKS);
    /** Digs by 1.8's hardness and tool speeds. */
    public static final ClientFact LEGACY_MINING = new ClientFact(ClientRange.LEGACY, Capability.LEGACY_MINING);
    /** Stays upright in a low space; and swimming; and gliding. */
    public static final ClientFact NO_CRAWL_POSE = new ClientFact(ClientRange.LEGACY, Capability.CRAWL_POSE_OFF);
    public static final ClientFact NO_SWIM_POSE = new ClientFact(ClientRange.LEGACY, Capability.SWIM_POSE_OFF);
    public static final ClientFact NO_GLIDE_POSE = new ClientFact(ClientRange.LEGACY, Capability.GLIDE_POSE_OFF);
    /** Starts an item use while mining; mines on while one is in use; waits nothing after a swing at nothing. */
    public static final ClientFact USES_WHILE_MINING = new ClientFact(ClientRange.V1_7, Capability.LEFT_CLICK_ITEM_USE);
    public static final ClientFact MINES_WHILE_USING = new ClientFact(ClientRange.V1_7, Capability.MINING_ITEM_USE);
    public static final ClientFact NO_MISS_PENALTY = new ClientFact(ClientRange.V1_7, Capability.MISS_PENALTY);
    /** Stands in the server's {@code PlayerBox}; no client does unasked. */
    public static final ClientFact PLAYER_BOX = new ClientFact(ClientRange.NONE, Capability.PLAYER_BOX);
    /** Picks entities with 1.8's 0.1 border, on an empty hand too. */
    public static final ClientFact PICK_BORDER = new ClientFact(ClientRange.LEGACY, Capability.PICK_MARGIN);
    /** Plays none of its own world sounds; 1.8's local sound calls are empty. */
    public static final ClientFact SERVER_SOUNDS = new ClientFact(ClientRange.LEGACY, null);
    /** Hears its own block placing only from the server. */
    public static final ClientFact SERVER_PLACE_SOUND = new ClientFact(ClientRange.LEGACY, Capability.SERVER_PLACE_SOUND);
    /** Tilts from a hurt animation packet; ViaBackwards turns it into a second hurt for an older client. */
    public static final ClientFact HURT_TILT = new ClientFact(ClientRange.from(ClientVersion.HURT_TILT_PROTOCOL), null);
    /** Slows to the tick rate it is sent; none runs past 20. */
    public static final ClientFact TICK_RATE = new ClientFact(ClientRange.from(ClientVersion.TICK_RATE_PROTOCOL), null);

    public boolean holds(int protocol, @NotNull ClientModState mods) {
        return versions.covers(protocol) || capability != null && mods.defers(capability);
    }
}
