package io.github.term4.polyp.mechanics.consumable;

import net.minestom.server.event.EventDispatcher;
import io.github.term4.polyp.api.event.consume.RandomTeleportEvent;
import io.github.term4.polyp.mechanics.damage.types.fall.FallDamage;
import io.github.term4.polyp.util.BlockContact;
import io.github.term4.polyp.world.MechanicsWorld;
import net.kyori.adventure.sound.Sound;
import net.minestom.server.coordinate.Pos;
import net.minestom.server.entity.LivingEntity;
import net.minestom.server.instance.Instance;
import net.minestom.server.instance.block.Block;
import net.minestom.server.network.packet.server.play.EntityStatusPacket;
import net.minestom.server.sound.SoundEvent;
import net.minestom.server.world.DimensionType;
import org.jetbrains.annotations.Nullable;

import java.util.random.RandomGenerator;

/** Vanilla's {@code randomTeleport}: a spot within {@code diameter}, dropped to the first floor below, kept only if clear and dry. */
public record RandomTeleport(int attempts, @Nullable SoundEvent sound) {

    /** {@code TeleportRandomlyConsumeEffect}: 16 tries, the chorus sound. */
    public static final RandomTeleport VANILLA = new RandomTeleport(16, SoundEvent.ITEM_CHORUS_FRUIT_TELEPORT);

    private static final byte TELEPORT_PARTICLES = 46;

    public boolean teleport(LivingEntity user, float diameter, RandomGenerator random) {
        Instance instance = user.getInstance();
        if (instance == null) return false;
        MechanicsWorld world = MechanicsWorld.of(user);
        DimensionType dim = world.dimension();
        Pos from = user.getPosition();
        for (int i = 0; i < attempts; i++) {
            double x = from.x() + (random.nextDouble() - 0.5) * diameter;
            double y = Math.clamp(from.y() + (random.nextDouble() - 0.5) * diameter, dim.minY(), dim.minY() + dim.logicalHeight() - 1);
            double z = from.z() + (random.nextDouble() - 0.5) * diameter;
            Pos to = landing(world, instance, from.withCoord(x, y, z), dim.minY());
            if (to == null || !clear(world, user, to)) continue;
            RandomTeleportEvent event = new RandomTeleportEvent(user, from, to);
            EventDispatcher.call(event);
            if (event.isCancelled()) return false;
            to = event.target();
            if (user.getVehicle() != null) user.getVehicle().removePassenger(user);
            user.teleport(to);
            user.sendPacketToViewersAndSelf(new EntityStatusPacket(user.getEntityId(), TELEPORT_PARTICLES));
            if (sound != null) instance.playSound(Sound.sound(sound, Sound.Source.PLAYER, 1f, 1f), to.x(), to.y(), to.z());
            FallDamage.resetFallDistance(user);
            return true;
        }
        return false;
    }

    private static @Nullable Pos landing(MechanicsWorld world, Instance instance, Pos at, int minY) {
        if (!instance.isChunkLoaded(at)) return null;
        int bx = at.blockX(), bz = at.blockZ();
        int by = at.blockY();
        double y = at.y();
        while (by > minY) {
            if (BlockContact.blocksMotion(world.getBlock(bx, by - 1, bz))) return at.withY(y);
            y--;
            by--;
        }
        return null;
    }

    private static boolean clear(MechanicsWorld world, LivingEntity user, Pos to) {
        var box = user.getBoundingBox();
        if (BlockContact.scanShapes(world, to, box, 0, hit -> true)) return false;
        return !BlockContact.scan(world, to, box, RandomTeleport::wet);
    }

    private static boolean wet(Block block) {
        return block.registry().isLiquid() || "true".equals(block.getProperty("waterlogged"));
    }
}
