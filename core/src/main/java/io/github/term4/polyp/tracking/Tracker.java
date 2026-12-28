package io.github.term4.polyp.tracking;

import net.minestom.server.event.Event;
import net.minestom.server.event.EventNode;
import io.github.term4.polyp.Polyp;

/**
 * A listener node that stamps per-player transient state. Enabled trackers mount under {@code polyp:trackers} at
 * {@link Polyp#init() init()}.
 */
public interface Tracker {

    EventNode<? extends Event> node();

    /** One-time hook run at install, before {@link #node()} mounts. */
    default void start() {}
}
