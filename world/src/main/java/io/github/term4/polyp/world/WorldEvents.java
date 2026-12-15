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

/** Per-world event nodes, mapped like {@code instance.eventNode()}: one lookup per event, whatever the world count. */
public final class WorldEvents {

    /** The world an event happens in: a {@link WorldEvent}'s own, else its entity's. */
    public static final EventFilter<Event, MechanicsWorld> FILTER =
            EventFilter.from(Event.class, MechanicsWorld.class, WorldEvents::worldOf);

    private static final String ROOT = "polyp:worlds";
    // Minestom holds mapped nodes weakly: the world keeps its own alive
    private static final Tag<EventNode<Event>> NODE = Tag.Transient("polyp:world-events");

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

    private static synchronized EventNode<Event> root() {
        GlobalEventHandler global = MinecraftServer.getGlobalEventHandler();
        for (EventNode<Event> child : global.getChildren()) {
            if (child.getName().equals(ROOT)) return child;
        }
        // last among the global node's children, after Polyp's own listeners
        EventNode<Event> root = EventNode.all(ROOT).setPriority(Integer.MAX_VALUE);
        global.addChild(root);
        return root;
    }
}
