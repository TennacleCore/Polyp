package io.github.term4.polyp.platform.player;

import net.minestom.server.entity.Metadata;
import net.minestom.server.entity.MetadataDef;
import net.minestom.server.network.packet.server.play.EntityMetaDataPacket;

import java.util.HashMap;
import java.util.Map;

/** A player's metadata as others get it under {@link PlayerConfig#maskHealth}: alive or dead, never how much. */
final class HealthMask {

    private static final int HEALTH = MetadataDef.LivingEntity.HEALTH.index();
    private static final int ABSORPTION = MetadataDef.Player.ADDITIONAL_HEARTS.index();
    private static final float ALIVE = 1f;

    private HealthMask() {}

    static EntityMetaDataPacket apply(EntityMetaDataPacket packet) {
        Map<Integer, Metadata.Entry<?>> entries = packet.entries();
        // 0 stays: it plays the death
        boolean health = entries.get(HEALTH) instanceof Metadata.Entry<?> e && e.value() instanceof Float f && f > 0;
        boolean absorption = entries.containsKey(ABSORPTION);
        if (!health && !absorption) return packet;
        Map<Integer, Metadata.Entry<?>> masked = new HashMap<>(entries);
        if (health) masked.put(HEALTH, Metadata.Float(ALIVE));
        if (absorption) masked.put(ABSORPTION, Metadata.Float(0f));
        return new EntityMetaDataPacket(packet.entityId(), masked);
    }
}
