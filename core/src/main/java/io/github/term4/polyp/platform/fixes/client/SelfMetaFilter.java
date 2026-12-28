package io.github.term4.polyp.platform.fixes.client;

import net.minestom.server.entity.Metadata;
import net.minestom.server.entity.MetadataDef;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import io.github.term4.polyp.platform.player.PolypPlayer;

/**
 * Which metadata entries are suppressed to the player they belong to (the self-echo "meta fix"): modern clients
 * predict state (sneak, sprint, pose, item use) locally, and the server echoing it back causes a one-tick stutter.
 * Viewers always get the full packet.
 *
 * @see PolypPlayer
 */
public final class SelfMetaFilter {

    private final Set<Integer> suppressedIndices = new HashSet<>();
    private final Map<Integer, Byte> suppressedBits = new HashMap<>();
    private boolean suppressAttributes = false;

    /** Suppresses an entire metadata index (e.g. {@link MetadataDef#POSE}) from the self-echo. */
    public SelfMetaFilter suppressIndex(MetadataDef.Entry<?> entry) {
        suppressedIndices.add(entry.index());
        return this;
    }

    /** Suppresses specific bits of a flag byte; other bits at the same index (on-fire, glowing) pass through. */
    public SelfMetaFilter suppressBit(MetadataDef.Entry.BitMask entry) {
        int idx = entry.index();
        byte existing = suppressedBits.getOrDefault(idx, (byte) 0);
        suppressedBits.put(idx, (byte) (existing | entry.bitMask()));
        return this;
    }

    /** Suppresses the sprint toggle's {@code EntityAttributesPacket} echo; any other attribute change goes through. */
    public SelfMetaFilter suppressAttributes(boolean suppress) {
        this.suppressAttributes = suppress;
        return this;
    }

    public boolean suppressAttributes() {
        return suppressAttributes;
    }

    /**
     * Filtered copy of {@code entries} with the configured data stripped, or {@code null} if nothing matched.
     * {@code previous} holds the flag bytes last sent for this entity, by index.
     */
    public Map<Integer, Metadata.Entry<?>> filter(Map<Integer, Metadata.Entry<?>> entries, Map<Integer, Byte> previous) {
        Map<Integer, Metadata.Entry<?>> result = null;
        boolean modified = false;

        for (var e : entries.entrySet()) {
            int idx = e.getKey();
            Byte suppressMask = suppressedBits.get(idx);
            if (suppressMask != null && e.getValue().value() instanceof Byte flags) {
                // a client overwrites the whole byte, so a server-owned bit's change (glowing, on fire) goes out whole;
                // stripping or zeroing the predicted bits instead would unsprint the client or lose the change
                byte before = previous.getOrDefault(idx, (byte) 0);
                if (((flags ^ before) & ~suppressMask) != 0) continue;
                if (!modified) {
                    result = new HashMap<>(entries);
                    modified = true;
                }
                result.remove(idx);
            } else if (suppressedIndices.contains(idx)) {
                if (!modified) {
                    result = new HashMap<>(entries);
                    modified = true;
                }
                result.remove(idx);
            }
        }
        return result;
    }

    public static SelfMetaFilter defaultPlayerFilter() {
        return new SelfMetaFilter()
                .suppressBit((MetadataDef.Entry.BitMask) MetadataDef.IS_CROUCHING)
                .suppressBit((MetadataDef.Entry.BitMask) MetadataDef.IS_SPRINTING)
                .suppressIndex(MetadataDef.POSE)
                .suppressIndex(MetadataDef.LivingEntity.LIVING_ENTITY_FLAGS)
                .suppressAttributes(true);
    }
}
