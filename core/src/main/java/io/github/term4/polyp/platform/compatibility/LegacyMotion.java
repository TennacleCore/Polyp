package io.github.term4.polyp.platform.compatibility;

import io.github.term4.polyp.platform.player.PolypPlayer;
import io.github.term4.polyp.tracking.motion.LegacyVelocity;
import net.minestom.server.MinecraftServer;
import net.minestom.server.coordinate.Vec;
import net.minestom.server.property.ServerProperties;
import net.minestom.server.network.ConnectionState;
import net.minestom.server.network.NetworkBuffer;
import net.minestom.server.network.packet.server.SendablePacket;
import net.minestom.server.network.packet.server.common.PluginMessagePacket;
import net.minestom.server.network.packet.server.play.EntityImpulsePacket;
import net.minestom.server.network.packet.server.play.EntityVelocityPacket;
import net.minestom.server.network.packet.server.play.SpawnEntityPacket;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.nio.ByteBuffer;

/**
 * Motion in 1.8's own numbers on a mod's channels, where the modern LpVec3 wire rounds: a velocity as shorts
 * ({@code VarInt} entity id, three {@code Short}s), an explosion's push as three floats. The client runs both through
 * the same packet queue as the vanilla ones, so they land when those would have.
 */
public final class LegacyMotion {

    private LegacyMotion() {}

    /**
     * The packet as it goes to the connection, rewritten for a client whose mod took that kind. Applied
     * where a packet leaves for the queue, past the delays, which judge it as the motion it was. A velocity that
     * skips {@code sendPacket} (Minestom's {@code showPlayer}) stays vanilla, which the mod reads too.
     */
    public static @NotNull SendablePacket swap(@NotNull PolypPlayer player, @NotNull SendablePacket packet) {
        String shorts = player.compat().velocityShortsChannel(), push = player.compat().explosionPushChannel();
        if (shorts == null && push == null) return packet;
        return switch (SendablePacket.extractServerPacket(ConnectionState.PLAY, packet)) {
            case EntityVelocityPacket velocity when shorts != null -> velocity(shorts, velocity);
            case EntityImpulsePacket impulse when push != null && impulse.entityId() == player.getEntityId() -> push(push, impulse.impulse());
            case null, default -> packet;
        };
    }

    /** The exact velocity a spawn just sent should carry, as the mod's shorts, or null when the spawn's own will do. */
    public static @Nullable SendablePacket afterSpawn(@NotNull PolypPlayer player, @NotNull SendablePacket packet) {
        String shorts = player.compat().velocityShortsChannel();
        if (shorts == null) return null;
        if (!(SendablePacket.extractServerPacket(ConnectionState.PLAY, packet) instanceof SpawnEntityPacket spawn)
                || spawn.velocity().isZero()) return null;
        return velocity(shorts, new EntityVelocityPacket(spawn.entityId(), spawn.velocity()));
    }

    private static PluginMessagePacket push(String channel, Vec push) {
        ByteBuffer out = ByteBuffer.allocate(3 * Float.BYTES);
        return new PluginMessagePacket(channel, out.putFloat((float) push.x()).putFloat((float) push.y()).putFloat((float) push.z()).array());
    }

    private static PluginMessagePacket velocity(String channel, EntityVelocityPacket vel) {
        // b/t on the packet, b/s for wireShorts; clamped at the 1.8 cap, like Via
        short[] s = LegacyVelocity.wireShorts(vel.velocity().mul(ServerProperties.SERVER_TICKS_PER_SECOND.get()), LegacyVelocity.DEFAULT_CAP);
        return new PluginMessagePacket(channel, payload(vel.entityId(), s[0], s[1], s[2]));
    }

    static byte @NotNull [] payload(int entityId, short vx, short vy, short vz) {
        NetworkBuffer buffer = NetworkBuffer.resizableBuffer(16, MinecraftServer.process());
        buffer.write(NetworkBuffer.VAR_INT, entityId);
        buffer.write(NetworkBuffer.SHORT, vx);
        buffer.write(NetworkBuffer.SHORT, vy);
        buffer.write(NetworkBuffer.SHORT, vz);
        byte[] out = new byte[(int) buffer.writeIndex()];
        buffer.copyTo(0, out, 0, out.length);
        return out;
    }
}
