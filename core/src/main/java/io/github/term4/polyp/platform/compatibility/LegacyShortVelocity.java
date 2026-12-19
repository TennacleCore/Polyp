package io.github.term4.polyp.platform.compatibility;

import io.github.term4.polyp.platform.player.PolypPlayer;
import io.github.term4.polyp.tracking.motion.LegacyVelocity;
import net.minestom.server.MinecraftServer;
import net.minestom.server.property.ServerProperties;
import net.minestom.server.network.ConnectionState;
import net.minestom.server.network.NetworkBuffer;
import net.minestom.server.network.packet.server.SendablePacket;
import net.minestom.server.network.packet.server.ServerPacket;
import net.minestom.server.network.packet.server.common.PluginMessagePacket;
import net.minestom.server.network.packet.server.play.EntityVelocityPacket;
import org.jetbrains.annotations.NotNull;

/**
 * A velocity as 1.8 shorts ({@code VarInt} entity id, three {@code Short}s) on a mod's {@code velocity_shorts} channel,
 * byte-exact where the modern LpVec3 wire isn't. The client runs it through the same packet queue as
 * {@code SET_ENTITY_MOTION}, so it lands when the vanilla packet would have.
 */
public final class LegacyShortVelocity {

    private LegacyShortVelocity() {}

    /**
     * The packet as it goes to the connection: a velocity becomes the shorts for a client whose mod took them. Applied
     * where a packet leaves for the queue, past the delays, which judge it as the velocity it was. A velocity that
     * skips {@code sendPacket} (Minestom's {@code showPlayer}) stays vanilla, which the mod reads too.
     */
    public static @NotNull SendablePacket swap(@NotNull PolypPlayer player, @NotNull SendablePacket packet) {
        String channel = player.compat().velocityShortsChannel();
        if (channel == null) return packet;
        ServerPacket p = SendablePacket.extractServerPacket(ConnectionState.PLAY, packet);
        if (!(p instanceof EntityVelocityPacket vel)) return packet;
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
