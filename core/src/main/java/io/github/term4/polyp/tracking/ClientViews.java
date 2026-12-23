package io.github.term4.polyp.tracking;

import io.github.term4.polyp.api.event.client.ClientChangedEvent;
import io.github.term4.polyp.platform.player.PolypPlayer;
import net.minestom.server.entity.Player;
import net.minestom.server.event.EventDispatcher;
import org.jetbrains.annotations.NotNull;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Consumer;
import java.util.function.Function;

/**
 * What was sent from a client's facts goes stale when they change after the join. Each view names what it was drawn
 * from; {@link #update} re-draws the ones a change moved, once each.
 */
public final class ClientViews {

    private record View(String name, Function<PolypPlayer, Object> key, Consumer<PolypPlayer> refresh) {}

    private final ClientInfoTracker info;
    private final List<View> views = new CopyOnWriteArrayList<>();

    ClientViews(@NotNull ClientInfoTracker info) { this.info = info; }

    /** Views refresh in registration order, each compared after the ones before it refreshed. */
    public void register(@NotNull String name, @NotNull Function<PolypPlayer, Object> key, @NotNull Consumer<PolypPlayer> refresh) {
        views.removeIf(v -> v.name.equals(name));
        views.add(new View(name, key, refresh));
    }

    public void unregister(@NotNull String name) { views.removeIf(v -> v.name.equals(name)); }

    /** Runs {@code change}, re-draws what it moved, and fires {@link ClientChangedEvent} when the client itself changed. */
    public void update(@NotNull Player player, @NotNull Runnable change) {
        if (!(player instanceof PolypPlayer op)) {
            change.run();
            return;
        }
        List<View> all = List.copyOf(views);
        List<Object> before = new ArrayList<>(all.size());
        for (View view : all) before.add(view.key.apply(op));
        Client was = Client.of(player, info);
        change.run();
        for (int i = 0; i < all.size(); i++) {
            View view = all.get(i);
            if (!Objects.equals(before.get(i), view.key.apply(op))) view.refresh.accept(op);
        }
        Client now = Client.of(player, info);
        if (!was.equals(now)) EventDispatcher.call(new ClientChangedEvent(player, was, now));
    }
}
