package io.github.term4.polyp.platform.compatibility;

import net.minestom.server.MinecraftServer;
import net.minestom.server.entity.Player;
import net.minestom.server.network.NetworkBuffer;
import net.minestom.server.network.packet.server.common.PluginMessagePacket;
import org.jetbrains.annotations.NotNull;

/**
 * A velocity as 1.8 shorts ({@code VarInt} entity id, three {@code Short}s) on a mod's {@code velocity_shorts} channel,
 * byte-exact where the modern LpVec3 wire isn't. The client runs it through the same packet queue as
 * {@code SET_ENTITY_MOTION}, so it lands when the vanilla packet would have.
 */
final class LegacyShortVelocity {

    private LegacyShortVelocity() {}

    // straight to the connection: the velocity it replaces already passed the player's rewrites and delays
    static void send(@NotNull Player player, @NotNull String channel, int entityId, short vx, short vy, short vz) {
        player.getPlayerConnection().sendPacket(new PluginMessagePacket(channel, payload(entityId, vx, vy, vz)));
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
