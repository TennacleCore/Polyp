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
    /** Picks entities with 1.8's 0.1 border, on an empty hand too. */
    public static final ClientFact PICK_BORDER = new ClientFact(ClientRange.LEGACY, Capability.PICK_MARGIN);
    /** Slows to the tick rate it is sent; none runs past 20. */
    public static final ClientFact TICK_RATE = new ClientFact(ClientRange.from(ClientVersion.TICK_RATE_PROTOCOL), null);

    public boolean holds(int protocol, @NotNull ClientModState mods) {
        return versions.covers(protocol) || capability != null && mods.defers(capability);
    }
}
