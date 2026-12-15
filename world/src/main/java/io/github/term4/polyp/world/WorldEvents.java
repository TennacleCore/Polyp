package io.github.term4.polyp.world;

import net.minestom.server.MinecraftServer;
import net.minestom.server.event.Event;
import net.minestom.server.event.EventFilter;
import net.minestom.server.event.EventNode;
import net.minestom.server.event.GlobalEventHandler;
import net.minestom.server.event.trait.EntityEvent;
import net.minestom.server.tag.Tag;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Per-world event nodes, mapped like {@code instance.eventNode()}: one lookup per event, whatever the world count.
 * A tree node costs one more lookup per depth that has tree listeners.
 */
public final class WorldEvents {

    /** The world an event happens in: a {@link WorldEvent}'s own, else its entity's. */
    public static final EventFilter<Event, MechanicsWorld> FILTER =
            EventFilter.from(Event.class, MechanicsWorld.class, WorldEvents::worldOf);

    private static final String ROOT = "polyp:worlds";
    // Minestom holds mapped nodes weakly: the world keeps its own alive
    private static final Tag<EventNode<Event>> NODE = Tag.Transient("polyp:world-events");
    private static final Tag<EventNode<Event>> TREE_NODE = Tag.Transient("polyp:world-tree-events");
    // one per depth, so the mapped lookup dedupes them across worlds
    private static final Map<Integer, EventFilter<Event, MechanicsWorld>> AT_DEPTH = new ConcurrentHashMap<>();

    private WorldEvents() {}

    public static @Nullable MechanicsWorld worldOf(@NotNull Event event) {
        if (event instanceof WorldEvent w) {
            MechanicsWorld world = w.world();
            if (world != null) return world;
        }
        return event instanceof EntityEvent e ? MechanicsWorld.find(e.getEntity()) : null;
    }

    static @NotNull EventNode<Event> nodeOf(@NotNull MechanicsWorld world) {
        EventNode<Event> node = world.getTag(NODE);
        if (node != null) return node;
        node = root().map(world, FILTER); // a racing call gets the same node back
        world.setTag(NODE, node);
        return node;
    }

    static @NotNull EventNode<Event> treeNodeOf(@NotNull MechanicsWorld world) {
        EventNode<Event> node = world.getTag(TREE_NODE);
        if (node != null) return node;
        int depth = depth(world);
        node = depthHolder(depth).map(world, atDepth(depth));
        world.setTag(TREE_NODE, node);
        return node;
    }

    private static EventFilter<Event, MechanicsWorld> atDepth(int depth) {
        return AT_DEPTH.computeIfAbsent(depth, d ->
                EventFilter.from(Event.class, MechanicsWorld.class, e -> ancestorAt(worldOf(e), d)));
    }

    static @Nullable MechanicsWorld ancestorAt(@Nullable MechanicsWorld world, int depth) {
        if (world == null) return null;
        int steps = depth(world) - depth;
        if (steps < 0) return null;
        while (steps-- > 0) world = world.parent();
        return world;
    }

    private static int depth(MechanicsWorld world) {
        int depth = 0;
        for (MechanicsWorld p = world.parent(); p != null; p = p.parent()) depth++;
        return depth;
    }

    private static synchronized EventNode<Event> root() {
        GlobalEventHandler global = MinecraftServer.getGlobalEventHandler();
        EventNode<Event> root = child(global, ROOT);
        if (root != null) return root;
        // last among the global node's children, after Polyp's own listeners
        root = EventNode.all(ROOT).setPriority(Integer.MAX_VALUE);
        global.addChild(root);
        return root;
    }

    // under the root, so a world's own node runs first; the deepest ancestor's tree node next
    private static synchronized EventNode<Event> depthHolder(int depth) {
        EventNode<Event> root = root();
        String name = ROOT + ":tree:" + depth;
        EventNode<Event> holder = child(root, name);
        if (holder != null) return holder;
        holder = EventNode.all(name).setPriority(-depth);
        root.addChild(holder);
        return holder;
    }

    private static @Nullable EventNode<Event> child(EventNode<Event> parent, String name) {
        for (EventNode<Event> child : parent.getChildren()) {
            if (child.getName().equals(name)) return child;
        }
        return null;
    }
}
