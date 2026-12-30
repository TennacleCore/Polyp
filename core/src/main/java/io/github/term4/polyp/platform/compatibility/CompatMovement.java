package io.github.term4.polyp.platform.compatibility;

import io.github.term4.polyp.api.event.movement.SetbackEvent;
import io.github.term4.polyp.mechanics.blocks.DigTime;
import io.github.term4.polyp.platform.clientmods.Capability;
import io.github.term4.polyp.MechanicsKeys;
import io.github.term4.polyp.Polyp;
import io.github.term4.polyp.mechanics.damage.DamageSystem;
import io.github.term4.polyp.platform.player.PolypPlayer;
import io.github.term4.polyp.tracking.ClientFact;
import io.github.term4.polyp.tracking.ClientInfoTracker;
import io.github.term4.polyp.tracking.SprintTracker;
import io.github.term4.polyp.tracking.motion.MotionTracker;
import io.github.term4.polyp.util.tick.TickSystem;
import io.github.term4.polyp.world.MechanicsWorld;
import io.github.term4.polyp.util.BlockContact;
import io.github.term4.polyp.util.LegacyShapes;
import net.minestom.server.collision.BoundingBox;
import net.minestom.server.coordinate.BlockVec;
import net.minestom.server.coordinate.Point;
import net.minestom.server.coordinate.Pos;
import net.minestom.server.coordinate.Vec;
import net.minestom.server.entity.GameMode;
import net.minestom.server.entity.Player;
import net.minestom.server.entity.RelativeFlags;
import net.minestom.server.event.EventDispatcher;
import net.minestom.server.event.EventFilter;
import net.minestom.server.event.EventListener;
import net.minestom.server.event.EventNode;
import net.minestom.server.event.player.PlayerMoveEvent;
import net.minestom.server.event.player.PlayerPacketEvent;
import net.minestom.server.event.trait.PlayerEvent;
import net.minestom.server.instance.block.Block;
import net.minestom.server.network.packet.client.play.ClientPlayerActionPacket;
import net.minestom.server.network.packet.server.play.EntityVelocityPacket;
import net.minestom.server.network.packet.server.play.PlayerPositionAndLookPacket;
import net.minestom.server.tag.Tag;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.Set;

/**
 * The {@code PlayerMoveEvent} home for the compat movement restrictions. Speed restrictions are modern-clients-only and
 * always skip the knockback i-frame window so a hit still launches; {@code restrictMovement} rejects only a move that
 * NEWLY puts the hitbox into a solid block (a stuck player can still slide out), set back without an absolute-view snap
 * (camera kept). Installed once; inert unless a player's config enables a restriction.
 *
 * <p>Plain server API throughout, so foreign-provider players get these too (tag-carried {@link CompatState},
 * policy re-resolved per move); the packet-level compat elsewhere still needs {@code PolypPlayer}.
 */
public final class CompatMovement {

    private static final double MIN_MOVE_SQ = 1.0e-8;
    /** How long the client may go without the server's block back. */
    private static final int DUG_TICKS = 20;
    /** An unanswered setback is dropped after this, as 1.8 re-teleports. */
    private static final int SETBACK_TICKS = 20;

    /** Foreign-provider players' state; mod sessions stay empty (undetectable without the provider). */
    private static final Tag<CompatState> FALLBACK_COMPAT = Tag.Transient("polyp:compat-movement-fallback");

    private CompatMovement() {}

    public static void install(Polyp polyp) {
        EventNode<@NotNull PlayerEvent> node = EventNode.type("polyp:compat-movement", EventFilter.PLAYER);
        // resolve the trackers lazily - install runs before they're created in init()
        node.addListener(PlayerMoveEvent.class, e -> onMove(polyp, e));
        // a world that routes its own digs cancels the packet
        node.addListener(EventListener.builder(PlayerPacketEvent.class).ignoreCancelled(false)
                .handler(e -> trackDug(polyp, e)).build());
        polyp.install(node);
    }

    private static @Nullable CompatState compatOf(Polyp polyp, Player player) {
        if (player instanceof PolypPlayer op) return op.compat();
        // PlayerConfigApplier is provider-gated, so nothing pushes policy changes here - re-resolve each move
        CompatConfig cfg = polyp.profiles().resolve(player, MechanicsKeys.COMPAT);
        CompatState c = player.getTag(FALLBACK_COMPAT);
        if (c == null) {
            if (cfg == null) return null; // no policy anywhere: keep the move path allocation-free
            c = new CompatState();
            player.setTag(FALLBACK_COMPAT, c);
        }
        c.apply(cfg, player);
        return c;
    }

    private static void trackDug(Polyp polyp, PlayerPacketEvent event) {
        Player player = event.getPlayer();
        ClientPlayerActionPacket dig = event.getPacket() instanceof ClientPlayerActionPacket p ? p : null;
        CompatState c = dig != null ? compatOf(polyp, player)
                : player instanceof PolypPlayer op ? op.compat() : player.getTag(FALLBACK_COMPAT);
        if (c == null || (dig == null && c.dug().isEmpty()) || player.getInstance() == null) return;
        MechanicsWorld world = MechanicsWorld.viewed(player);
        long now = TickSystem.tick(player);
        c.dug().entrySet().removeIf(e -> now < e.getValue().tick() || now - e.getValue().tick() > DUG_TICKS
                || !player.getInstance().isChunkLoaded(e.getKey())
                || world.getBlock(e.getKey()).stateId() != e.getValue().block().stateId());
        if (dig == null || !c.restrictMovement() || !player.getInstance().isChunkLoaded(dig.blockPosition())) return;
        BlockVec at = dig.blockPosition().asBlockVec();
        Block block = world.getBlock(at);
        boolean broken = switch (dig.status()) {
            case FINISHED_DIGGING -> true;
            case STARTED_DIGGING -> DigTime.ticks(block, player) == 0;
            default -> false;
        };
        if (broken && block.solid()) c.dug().put(at, new CompatState.Dug(block, now));
    }

    private static void onMove(Polyp polyp, PlayerMoveEvent event) {
        ClientInfoTracker clientInfo = polyp.clientInfo();
        SprintTracker sprintTracker = polyp.sprintTracker();
        Player player = event.getPlayer();
        CompatState c = compatOf(polyp, player);
        if (c == null) return;
        boolean collision = c.restrictMovement();
        boolean speed = c.anySpeedRestriction();
        if (!collision && !speed) return;
        // spectators noclip; a passenger's collision is the vehicle's - leave both alone
        if (player.getGameMode() == GameMode.SPECTATOR || player.getVehicle() != null) return;
        Pos from = player.getPosition();
        Pos to = event.getNewPosition();
        if (collision && awaitsSetback(player, c, from, to)) return;
        if (to.samePoint(from)) return; // look-only change: the hitbox didn't move
        if (player.getInstance() == null) return;
        MechanicsWorld world = MechanicsWorld.viewed(player); // the blocks the CLIENT renders, not the base world
        // a view-only observer (block view != binding) can legitimately disagree mid-resync - never bounce them
        if (collision && world != MechanicsWorld.of(player)) collision = false;

        BoundingBox box = player.getBoundingBox();
        Set<BlockVec> open = c.setbackRefusedBreak() ? Set.of() : c.dug().keySet();
        boolean legacy = collision && clientInfo.has(player, ClientFact.LEGACY_SHAPES);
        BlockVec entered = collision ? enteredBlock(world, box, from, to, open, legacy) : null;
        boolean stood = entered != null && c.dug().containsKey(entered); // the server never lost it, so the player was already up against it
        SetbackEvent setback = entered == null ? null
                : new SetbackEvent(player, from, to, entered, stood ? from : clearOf(world, box, entered, from, c, legacy));
        if (setback != null) EventDispatcher.call(setback);
        if (setback != null && !setback.isCancelled()) {
            Pos back = setback.back();
            Pos pos = hold(player, back, to);
            c.setSetback(new CompatState.Setback(back, TickSystem.tick(player)));
            c.setLastStep(null);
            player.sendPacket(new PlayerPositionAndLookPacket(-1, pos, Vec.ZERO, 0f, 0f, RelativeFlags.VIEW));
            if (c.setbackMomentum()) {
                Vec moved = to.sub(from).asVec();
                Vec kept = stood ? clipped(world, box, entered, from, moved, legacy) : moved;
                boolean landed = event.isOnGround() || (moved.y() < 0 && kept.y() == 0);
                Vec carried = MotionTracker.carried(player, kept, landed);
                player.sendPacket(new EntityVelocityPacket(player.getEntityId(), carried));
            }
            return;
        }
        if (collision) c.setLastStep(new CompatState.Step(from, to));

        // skip the knockback i-frame window: a hit's velocity would be clamped away
        if (!speed || clientInfo.isLegacy(player) || DamageSystem.isInvulnerableToDamage(player)) return;
        // legacy_fluids clients already move at 1.8 speed natively; the dampen would fight the 1.8 current
        if (c.restrictSwimSpeed() && player.isSprinting() && ClientEye.feetInWater(player, world)
                && !c.mods().defers(Capability.LEGACY_FLUIDS)) {
            dampenSwim(player, c, from, to);
            return;
        }
        restrictSprint(player, c, sprintTracker);
    }

    /** Moves sent before the client took its setback: refused unanswered, as a second one would throw it back again. */
    private static boolean awaitsSetback(Player player, CompatState c, Pos from, Pos to) {
        CompatState.Setback pending = c.setback();
        if (pending == null) return false;
        long waited = TickSystem.tick(player) - pending.tick();
        if (to.samePoint(pending.to()) || !from.samePoint(pending.to()) || waited < 0 || waited > SETBACK_TICKS) {
            c.setSetback(null);
            return false;
        }
        hold(player, from, to);
        return true;
    }

    /** Stands the player at {@code at} with {@code to}'s view. The yaw is one ULP off: an identical one reads as no move at all. */
    private static Pos hold(Player player, Pos at, Pos to) {
        Pos pos = at.withView(Math.nextUp(to.yaw()), to.pitch());
        player.refreshPosition(pos, false, false);
        return pos;
    }

    /** {@code moved} without the axes {@code block} stops. */
    private static Vec clipped(MechanicsWorld world, BoundingBox box, BlockVec block, Pos from, Vec moved, boolean legacy) {
        Block stops = world.getBlock(block);
        Point rel = from.sub(block);
        return new Vec(collides(stops, rel.add(moved.x(), 0, 0), box, legacy) ? 0 : moved.x(),
                collides(stops, rel.add(0, moved.y(), 0), box, legacy) ? 0 : moved.y(),
                collides(stops, rel.add(0, 0, moved.z()), box, legacy) ? 0 : moved.z());
    }

    /** {@code from}, or the move before it when {@code from} is within the setback clearance of {@code block}. */
    private static Pos clearOf(MechanicsWorld world, BoundingBox box, Point block, Pos from, CompatState c, boolean legacy) {
        double clearance = c.setbackClearance();
        CompatState.Step last = c.lastStep();
        if (clearance <= 0 || last == null || !last.to().samePoint(from)) return from;
        BoundingBox grown = box.growSymmetrically(clearance, clearance, clearance);
        return collides(world.getBlock(block), from.sub(block), grown, legacy) ? last.from() : from;
    }

    private static boolean collides(Block block, Point rel, BoundingBox box, boolean legacy) {
        return legacy ? LegacyShapes.collides(block, rel, box) : block.collisionShape().intersectBox(rel, box);
    }

    /**
     * Sneak/use 1.8 parity via the sprint state itself: while the CLIENT believes it's sprinting, {@code setSprinting(false)}
     * drops the server's {@code +0.3} sprint speed modifier + the sprint flag when sneaking/using, and restores it otherwise.
     * Reads tracked sprint, not {@code isSprinting()} (which we force off); {@code setSprinting} fires no sprint events, so
     * the tracker stays clean.
     */
    private static void restrictSprint(Player player, CompatState c, @Nullable SprintTracker sprintTracker) {
        if (!SprintTracker.isClientSprinting(sprintTracker, player)) {
            c.setSprintStripped(false); // the sprint we stripped is over; a stale flag would restore the NEXT one
            return;
        }
        boolean strip = (player.isSneaking() && c.lever(CompatConfig.SPRINT_SNEAK) == CompatConfig.SPRINT_STRIP)
                || (player.isUsingItem() && c.lever(CompatConfig.SPRINT_USE) == CompatConfig.SPRINT_STRIP);
        if (strip) {
            if (player.isSprinting()) { player.setSprinting(false); c.setSprintStripped(true); }
        } else if (c.sprintStripped()) {
            // restore ONLY the sprint WE stripped - a combat sprint-reset didn't set the flag, keeping the 1.8 w-tap requirement
            if (!player.isSprinting()) player.setSprinting(true);
            c.setSprintStripped(false);
        }
    }

    /** Hypixel-style swim cap: spam a reduced velocity each move instead of a position setback; vertical damps harder since holding space re-adds swim-up. */
    private static void dampenSwim(Player player, CompatState c, Pos from, Pos to) {
        double dx = to.x() - from.x(), dy = to.y() - from.y(), dz = to.z() - from.z();
        if (dx * dx + dy * dy + dz * dz <= MIN_MOVE_SQ) return;
        Vec velocity = new Vec(dx / c.swimFactor(), dy / c.swimVerticalFactor(), dz / c.swimFactor());
        player.sendPacket(new EntityVelocityPacket(player.getEntityId(), velocity));
    }


    /**
     * The solid block the move newly puts {@code box} into, or null. One it already overlaps at {@code from} is ignored,
     * so a player stuck in a block can still slide out; {@code open} cells count as air.
     */
    private static @Nullable BlockVec enteredBlock(MechanicsWorld world, BoundingBox box, Pos from, Pos to, Set<BlockVec> open,
                                                   boolean legacy) {
        var blocks = box.getBlocks(to);
        while (blocks.hasNext()) {
            var bp = blocks.next();
            Block block;
            try {
                block = world.getBlock(bp.blockX(), bp.blockY(), bp.blockZ(), Block.Getter.Condition.TYPE);
            } catch (Exception ignored) {
                continue; // unloaded chunk -> no collision
            }
            // passable blocks are meant to be occupied (vanilla ladders carry a wall-side slab, which was setting climb
            // moves back); scaffolding's dynamic shape Minestom doesn't model
            if (block == null || BlockContact.isPassable(block) || block.id() == Block.SCAFFOLDING.id()) continue;
            if (!collides(block, to.sub(bp.blockX(), bp.blockY(), bp.blockZ()), box, legacy)) continue;
            if (collides(block, from.sub(bp.blockX(), bp.blockY(), bp.blockZ()), box, legacy)) continue; // already inside -> allow sliding out
            BlockVec cell = new BlockVec(bp.blockX(), bp.blockY(), bp.blockZ());
            if (open.contains(cell)) continue;
            return cell;
        }
        return null;
    }
}
