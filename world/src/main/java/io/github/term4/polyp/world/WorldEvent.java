package io.github.term4.polyp.world;

import net.minestom.server.event.Event;
import org.jetbrains.annotations.Nullable;

/** An event that happens in a world: what routes it to {@link MechanicsWorld#eventNode()}. */
public interface WorldEvent extends Event {

    @Nullable MechanicsWorld world();
}
