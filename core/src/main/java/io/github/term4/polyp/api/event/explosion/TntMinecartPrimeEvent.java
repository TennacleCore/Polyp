package io.github.term4.polyp.api.event.explosion;

import io.github.term4.polyp.world.WorldEvent;
import io.github.term4.polyp.entity.TntMinecart;
import io.github.term4.polyp.world.MechanicsWorld;
import net.minestom.server.entity.Entity;
import net.minestom.server.event.trait.CancellableEvent;
import org.jetbrains.annotations.Nullable;

/** Fired before a TNT minecart's fuse starts; one that goes off at once fires {@link ExplosionEvent} alone. */
public final class TntMinecartPrimeEvent implements WorldEvent, CancellableEvent {

    public enum Cause {
        ACTIVATOR_RAIL,
        /** A hit that set it off (modern). */
        DAMAGE,
        API
    }

    private final TntMinecart cart;
    private final @Nullable Entity igniter;
    private final Cause cause;
    private int fuseTicks;
    private boolean cancelled;

    public TntMinecartPrimeEvent(TntMinecart cart, @Nullable Entity igniter, Cause cause, int fuseTicks) {
        this.cart = cart;
        this.igniter = igniter;
        this.cause = cause;
        this.fuseTicks = fuseTicks;
    }

    public TntMinecart cart() { return cart; }
    @Override public MechanicsWorld world() { return MechanicsWorld.of(cart); }
    public @Nullable Entity igniter() { return igniter; }
    public Cause cause() { return cause; }
    public int fuseTicks() { return fuseTicks; }
    public void fuseTicks(int ticks) { this.fuseTicks = ticks; }

    @Override public boolean isCancelled() { return cancelled; }
    @Override public void setCancelled(boolean cancel) { this.cancelled = cancel; }
}
