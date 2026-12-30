package io.github.term4.polyp.world;

import io.github.term4.polyp.util.tick.TickScaler;
import net.minestom.server.collision.Aerodynamics;
import net.minestom.server.collision.BoundingBox;
import net.minestom.server.collision.EntityCollisionResult;
import net.minestom.server.collision.PhysicsResult;
import net.minestom.server.coordinate.Point;
import net.minestom.server.coordinate.Pos;
import net.minestom.server.coordinate.Vec;
import net.minestom.server.entity.Entity;
import net.minestom.server.entity.Player;
import net.minestom.server.event.Event;
import net.minestom.server.event.EventNode;
import net.minestom.server.instance.Instance;
import net.minestom.server.instance.Weather;
import net.minestom.server.instance.WorldBorder;
import net.minestom.server.instance.block.Block;
import net.minestom.server.instance.block.BlockFace;
import net.minestom.server.network.packet.server.ServerPacket;
import net.minestom.server.tag.Tag;
import net.minestom.server.tag.Taggable;
import net.minestom.server.world.DimensionType;
import net.kyori.adventure.audience.Audience;
import net.kyori.adventure.nbt.CompoundBinaryTag;
import net.kyori.adventure.audience.ForwardingAudience;
import net.kyori.adventure.sound.Sound;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Supplier;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * The gameplay world an entity acts in. {@link InstanceWorld} wraps a plain Minestom {@link Instance} 1:1;
 * other implementations may virtualize it (isolated block/entity/viewer state over a shared instance).
 * {@link #instance()} is the escape hatch for Minestom APIs with no equivalent here.
 *
 * <p>Also a {@link Block.Getter}, an adventure {@link Audience} over {@link #players()}, and {@link Taggable}
 * (distinct from the instance's tags).
 */
public interface MechanicsWorld extends Block.Getter, ForwardingAudience, Taggable {

    Tag<MechanicsWorld> TAG = Tag.Transient("polyp:world");
    /** An entity's world binding, stamped when a virtual world spawns/admits it; absent = the instance's wrapper. */
    Tag<MechanicsWorld> ENTITY_TAG = Tag.Transient("polyp:entity-world");
    /**
     * A fresh, unspawned copy of the entity's current state, stamped by entities that support duplication
     * (drops, primed TNT). A world system's fork/respawn cloner reads it; absent = the entity doesn't copy.
     */
    Tag<Supplier<Entity>> ENTITY_COPY = Tag.Transient("polyp:entity-copy");
    /** {@link #ENTITY_COPY}'s disk twin: an NBT descriptor for world saves; {@code "id"} names its reviver. */
    Tag<Supplier<CompoundBinaryTag>> ENTITY_SAVE = Tag.Transient("polyp:entity-save");

    /** The world wrapping {@code instance} (cached on the instance itself). */
    static @NotNull MechanicsWorld of(@NotNull Instance instance) {
        MechanicsWorld world = instance.getTag(TAG);
        if (world == null) {
            // locked: TickContext.owns() compares wrappers by IDENTITY, so a racy duplicate is not benign
            synchronized (Resolver.class) {
                world = instance.getTag(TAG);
                if (world == null) {
                    world = new InstanceWorld(instance);
                    instance.setTag(TAG, world);
                }
            }
        }
        return world;
    }

    /** The world {@code entity} belongs to: its binding, else its instance's wrapper. The entity must be in a world. */
    static @NotNull MechanicsWorld of(@NotNull Entity entity) {
        MechanicsWorld bound = binding(entity);
        return bound != null ? bound : of(entity.getInstance());
    }

    /** {@link #of(Entity)} tolerating a removed entity: falls back to {@code instance} when it has no binding. */
    static @NotNull MechanicsWorld of(@NotNull Entity entity, @NotNull Instance instance) {
        MechanicsWorld bound = binding(entity);
        return bound != null ? bound : of(instance);
    }

    /** {@link #of(Entity)}, or null for an entity in no world. */
    static @Nullable MechanicsWorld find(@NotNull Entity entity) {
        MechanicsWorld bound = binding(entity);
        if (bound != null) return bound;
        Instance instance = entity.getInstance();
        return instance != null ? of(instance) : null;
    }

    /** The entity's virtual-world binding, or {@code null} for the plain instance (never touches the instance). */
    static @Nullable MechanicsWorld binding(@NotNull Entity entity) {
        return Holder.RESOLVER.resolve(entity);
    }

    /**
     * The world whose BLOCKS {@code player}'s client renders - what client-parity checks (movement, eye, dig)
     * collide against. Only differs from {@link #of(Entity)} for observers viewing a virtual world.
     */
    static @NotNull MechanicsWorld viewed(@NotNull Player player) {
        MechanicsWorld viewed = Holder.RESOLVER.viewedBlocks(player);
        return viewed != null ? viewed : of(player.getInstance());
    }

    /** {@link #viewed(Player)} generalized: the blocks physically around {@code entity} (non-players: their binding). */
    static @NotNull MechanicsWorld viewed(@NotNull Entity entity) {
        return entity instanceof Player p ? viewed(p) : of(entity);
    }

    /** A block view handed to a placement rule (a staged or routed one) names the world it reads and writes. */
    interface View extends Block.Getter {
        @NotNull MechanicsWorld world();
    }

    /** The world behind a rule's getter: a world, a {@link View}, or an instance; {@code null} for anything else. */
    static @Nullable MechanicsWorld ofView(@NotNull Block.Getter getter) {
        if (getter instanceof MechanicsWorld world) return world;
        if (getter instanceof View view) return view.world();
        if (getter instanceof Instance instance) return of(instance);
        return null;
    }

    /** See {@link Resolver#externallyTicked}. */
    static boolean externallyTicked(@NotNull Entity entity) {
        return Holder.RESOLVER.externallyTicked(entity);
    }

    /** {@code -1} when the server owns the tick. */
    static long externalTick(@NotNull Entity entity) {
        return Holder.RESOLVER.externalTick(entity);
    }

    /** See {@link Resolver#ownsCurrentTick}. */
    static boolean ownsCurrentTick(@NotNull Entity entity) {
        return Holder.RESOLVER.ownsCurrentTick(entity);
    }

    /** See {@link Resolver#runBetweenTicks}. */
    static boolean runBetweenTicks(@NotNull Entity entity, @NotNull Runnable task) {
        return Holder.RESOLVER.runBetweenTicks(entity, task);
    }

    /**
     * One movement step for a hand-driven entity, against ITS world's blocks - Minestom's {@code movementTick}
     * collides against the backing instance only, so an entity in a virtual world would fall through placed blocks
     * server-side. {@code velocityPerTick} is b/t and stays the caller's (an entity may keep its own motion state).
     * {@code commit} applies the entity's state writes, only when the landing chunk is loaded; the returned result
     * threads back in as {@code last}.
     */
    static @NotNull PhysicsResult step(@NotNull Entity entity, @NotNull Vec velocityPerTick,
                                       @Nullable PhysicsResult last, @NotNull Consumer<PhysicsResult> commit) {
        MechanicsWorld world = of(entity);
        PhysicsResult result = world.simulateMovement(entity.getPosition(), velocityPerTick, entity.getBoundingBox(),
                TickScaler.aerodynamics(entity, entity.getAerodynamics()), entity.hasNoGravity(), entity.hasPhysics(),
                entity.isOnGround(), last);
        if (world.isChunkLoaded(result.newPosition())) commit.accept(result);
        return result;
    }

    /**
     * Entity -> virtual world. Default reads {@link #ENTITY_TAG}; an external world system (e.g. Archipelago)
     * re-points it at its own binding. {@code null} = unbound - never fall back to the instance here (actors
     * may be world-less mid-action).
     */
    @FunctionalInterface
    interface Resolver {
        @Nullable MechanicsWorld resolve(@NotNull Entity entity);

        /** {@link #viewed(Player)}'s source; a view layer re-points this at its per-observer block view. */
        default @Nullable MechanicsWorld viewedBlocks(@NotNull Player player) {
            return resolve(player);
        }

        /** True while an external ticker owns the entity's tick - it must stay out of the global dispatcher. */
        default boolean externallyTicked(@NotNull Entity entity) {
            return false;
        }

        /** The owning external clock's tick for {@code entity}, or {@code -1} when the server owns its tick. */
        default long externalTick(@NotNull Entity entity) {
            return -1;
        }

        /**
         * Whether the CURRENT thread may run {@code entity}'s tick ({@code true} when server-owned). Covered
         * classes gate their tick on it: dispatcher eviction is a queued signal, so a stalled server can drive
         * a just-adopted entity late - ownership, not timing, closes the double-tick.
         */
        default boolean ownsCurrentTick(@NotNull Entity entity) {
            return true;
        }

        /**
         * Runs {@code task} soon, off the caller's thread, once {@code entity}'s tick owner is between ticks, and
         * never alongside that owner's tick. False = it can't; leave the work for the tick. Server-owned: the
         * dispatcher thread's lock, which the global scheduler's tick-start pass does not take, so scheduled tasks
         * can still overlap (experimental, possibly unstable).
         */
        default boolean runBetweenTicks(@NotNull Entity entity, @NotNull Runnable task) {
            if (externallyTicked(entity) || entity.getInstance() == null) return false;
            Thread.startVirtualThread(() -> {
                try {
                    entity.acquirable().sync(e -> task.run());
                } catch (IllegalStateException unassigned) {
                    // no dispatcher thread yet: the tick picks the work up
                }
            });
            return true;
        }

        Resolver DEFAULT = entity -> entity.getTag(ENTITY_TAG);
    }

    /** Returns the previous resolver so a wrapper can delegate to it. */
    static @NotNull Resolver resolver(@NotNull Resolver resolver) {
        Resolver previous = Holder.RESOLVER;
        Holder.RESOLVER = resolver;
        return previous;
    }

    final class Holder {
        private static volatile Resolver RESOLVER = Resolver.DEFAULT;
        private static final List<BlockChangeHook> CHANGES = new CopyOnWriteArrayList<>();
        private Holder() {}
    }

    /** The backing instance; prefer the world operations. */
    @NotNull Instance instance();

    @NotNull Block getBlock(@NotNull Point pos);

    @NotNull Block getBlock(int x, int y, int z);

    @NotNull Block getBlock(@NotNull Point pos, Block.Getter.@NotNull Condition condition);

    @NotNull Block getBlock(int x, int y, int z, Block.Getter.@NotNull Condition condition);

    void setBlock(@NotNull Point pos, @NotNull Block block);

    /**
     * Neighbor rule updates for a gameplay change at {@code pos}. Instance worlds no-op - their {@code setBlock}
     * already chains the base pipeline's rule updates; virtual worlds override.
     */
    default void applyPhysics(@NotNull Point pos) {}

    /** For a virtual world's {@link #setBlock} to call; an instance fires Minestom's own update event instead. */
    default void blockChanged(@NotNull Point pos, @NotNull Block previous, @NotNull Block now) {
        for (BlockChangeHook hook : Holder.CHANGES) hook.changed(this, pos, previous, now);
    }

    static boolean blockChangesHeard() { return !Holder.CHANGES.isEmpty(); }

    @FunctionalInterface
    interface BlockChangeHook {
        void changed(@NotNull MechanicsWorld world, @NotNull Point pos, @NotNull Block previous, @NotNull Block now);
    }

    /** Virtual worlds' single writes, a batch or a reset excepted. The returned runnable drops the hook. */
    static @NotNull Runnable onBlockChange(@NotNull BlockChangeHook hook) {
        Holder.CHANGES.add(hook);
        return () -> Holder.CHANGES.remove(hook);
    }

    /** {@code player} breaks the block at {@code pos} through the break event, as their dig would. */
    default void breakBlock(@NotNull Player player, @NotNull Point pos, @NotNull BlockFace face) {
        instance().breakBlock(player, pos, face);
    }

    /** One batch; a virtual world groups the client updates per section. */
    default void setBlocks(@NotNull Map<Point, Block> blocks) {
        blocks.forEach(this::setBlock);
    }

    boolean isChunkLoaded(@NotNull Point pos);

    boolean isChunkLoaded(int chunkX, int chunkZ);

    @NotNull DimensionType dimension();

    /** Whether {@code pos} is above or below the world's height: 1.8's {@code World.isValid} y range. */
    default boolean outsideHeight(@NotNull Point pos) {
        DimensionType dimension = dimension();
        return pos.blockY() < dimension.minY() || pos.blockY() >= dimension.minY() + dimension.height();
    }

    /** Stored block light (0-15) - a virtual world reads its own computed light where it differs from base. */
    default int getBlockLight(int x, int y, int z) {
        return instance().getBlockLight(x, y, z);
    }

    /** Stored sky EXPOSURE (0-15, time-independent - vanilla subtracts a time-of-day darken at query time). */
    default int getSkyLight(int x, int y, int z) {
        return instance().getSkyLight(x, y, z);
    }

    /** Swept box move against the world; unloaded chunks read SOLID (the safe default - exposure rays, movement). */
    PhysicsResult sweep(@NotNull BoundingBox box, @NotNull Pos position, @NotNull Vec velocity,
                        @Nullable PhysicsResult last, boolean singleCollision);

    /** Swept box move where unloaded chunks read EMPTY - projectile flight collides with loaded terrain only. */
    PhysicsResult sweepLoaded(@NotNull BoundingBox box, @NotNull Pos position, @NotNull Vec velocity,
                              @Nullable PhysicsResult last, boolean singleCollision);

    /** Swept entity collision along {@code velocity} (the projectile hit test). */
    Collection<EntityCollisionResult> sweepEntities(@NotNull BoundingBox box, @NotNull Pos position, @NotNull Vec velocity,
                                                    double extendRadius, @NotNull Function<Entity, Boolean> filter,
                                                    @Nullable PhysicsResult physics);

    /** One Minestom physics step against THIS world's blocks - the movementTick replacement on a virtual world. */
    PhysicsResult simulateMovement(@NotNull Pos position, @NotNull Vec velocityPerTick, @NotNull BoundingBox box,
                                   @NotNull Aerodynamics aerodynamics, boolean noGravity, boolean hasPhysics,
                                   boolean onGround, @Nullable PhysicsResult last);

    @NotNull WorldBorder worldBorder();

    boolean isInVoid(@NotNull Point pos);

    @NotNull Collection<@NotNull Entity> entities();

    @NotNull Collection<@NotNull Entity> nearbyEntities(@NotNull Point point, double range);


    /** This world's events, Polyp's and its entities': {@code instance.eventNode()} for a world. Not its children's. */
    default @NotNull EventNode<Event> eventNode() { return WorldEvents.nodeOf(this); }

    /** {@link #eventNode()} with every descendant's events too; nearer worlds' nodes run first. */
    default @NotNull EventNode<Event> treeEventNode() { return WorldEvents.treeNodeOf(this); }

    /** Puts {@code entity} into this world at {@code position} (a virtual world also binds it). */
    @NotNull CompletableFuture<Void> spawn(@NotNull Entity entity, @NotNull Pos position);

    /**
     * The world this one layers over, or {@code null} at the root. Layered worlds form a tree (a shard chain
     * reads child -> parent -> base); a plain instance world is always a root.
     */
    default @Nullable MechanicsWorld parent() { return null; }

    /** Gone for good: whatever a system keeps for this world can be dropped. */
    default boolean destroyed() { return false; }

    /** Worlds layered directly on this one. */
    default @NotNull Collection<? extends MechanicsWorld> children() { return List.of(); }

    /** The top of this world's layered family: itself when it has no parent. */
    default @NotNull MechanicsWorld root() {
        MechanicsWorld root = this;
        for (int guard = 0; root.parent() != null && guard < 64; guard++) root = root.parent();
        return root;
    }

    /** Every member, without materialising a collection - the send path's iteration. */
    default void forEachMember(@NotNull Consumer<Player> action) {
        for (Player p : players()) action.accept(p);
    }

    /**
     * Every member within {@code range} of {@code point} - a query about who is THERE, so members only: a
     * spectator watching a generator is not standing next to it. Indexed where the world can be (an instance
     * asks its entity tracker); the default walks the members with a distance check.
     */
    default void forEachMemberWithin(@NotNull Point point, double range, @NotNull Consumer<Player> action) {
        double rangeSq = range * range;
        for (Player p : players()) {
            if (p.getPosition().distanceSquared(point) <= rangeSq) action.accept(p);
        }
    }

    /** Every watcher, without materialising a collection. Implementations that snapshot in {@link #watchers()} override. */
    default void forEachWatcher(@NotNull Consumer<Player> action) {
        for (Player p : watchers()) action.accept(p);
    }

    /**
     * Visits this world's whole layered family, root first then depth-first, without building the list
     * {@link #family()} does - the per-send walk. Identity-visited like family(): a malformed link neither loops nor repeats.
     */
    default void forEachInFamily(@NotNull Consumer<MechanicsWorld> action) {
        Set<MechanicsWorld> seen = Collections.newSetFromMap(new IdentityHashMap<>());
        visitTree(root(), action, seen);
    }

    private static void visitTree(MechanicsWorld world, Consumer<MechanicsWorld> action,
                                  Set<MechanicsWorld> seen) {
        if (!seen.add(world)) return;
        action.accept(world);
        for (MechanicsWorld child : world.children()) visitTree(child, action, seen);
    }

    /** This world plus every ancestor and descendant - the whole layered family, roots first. */
    default @NotNull Collection<MechanicsWorld> family() {
        MechanicsWorld root = root();
        List<MechanicsWorld> out = new ArrayList<>();
        // worlds are compared by IDENTITY here (TickContext.owns does too); the set also stops a malformed link looping
        Set<MechanicsWorld> seen = Collections.newSetFromMap(new IdentityHashMap<>());
        ArrayDeque<MechanicsWorld> queue = new ArrayDeque<>(List.of(root));
        while (!queue.isEmpty()) {
            MechanicsWorld world = queue.poll();
            if (!seen.add(world)) continue;
            out.add(world);
            queue.addAll(world.children());
        }
        return out;
    }

    /** This world's own players - the audience gameplay targets. */
    @NotNull Collection<@NotNull Player> players();

    /** Everyone rendering this world: its players plus registered observers (spectators/staff). */
    @NotNull Collection<@NotNull Player> watchers();

    /** One packet to every {@link #watchers() watcher} (presentation, not mechanics targeting). */
    void broadcast(@NotNull ServerPacket packet);

    /** World FX to every {@link #watchers() watcher}. */
    void playSound(@NotNull Sound sound, @NotNull Point pos);

    @Override default @NotNull Iterable<? extends Audience> audiences() { return players(); }

    @NotNull Weather weather();

    /** Per-world weather on a virtual world (its viewers get it); the instance's on a plain one. */
    void setWeather(@NotNull Weather weather);

    /** Time of day of the default clock ({@code -1} when the dimension has none). */
    long time();

    /** A FIXED per-world time of day on a virtual world; the instance clock on a plain one. */
    void setTime(long time);

    long worldAge();

    void scheduleNextTick(@NotNull Consumer<MechanicsWorld> task);
}
