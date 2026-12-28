package io.github.term4.polyp.platform.clientmods;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.stream.Collectors;

/** One player's mod sessions, and which session took over each capability. */
public final class ClientModState {

    private volatile List<ModSession> sessions = List.of();
    private volatile Map<Capability, ModSession> providers = Map.of();

    /** Replaces the mod's earlier session, if any. */
    public synchronized void attach(@NotNull ModSession session) {
        List<ModSession> next = new ArrayList<>(sessions);
        next.removeIf(s -> s.mod().id().equals(session.mod().id()));
        next.add(session);
        sessions = List.copyOf(next);
    }

    public synchronized void clear() {
        sessions = List.of();
        providers = Map.of();
    }

    public boolean any() { return !sessions.isEmpty(); }

    /** In handshake order. */
    public @NotNull List<ModSession> sessions() { return sessions; }

    /** Given to a mod, and applied by it. */
    public boolean defers(@NotNull Capability capability) {
        ModSession s = providers.get(capability);
        return s != null && s.applied(capability);
    }

    public @Nullable ModSession session(@NotNull String modId) {
        for (ModSession s : sessions) if (s.mod().id().equals(modId)) return s;
        return null;
    }

    public @Nullable ModSession provider(@NotNull Capability capability) { return providers.get(capability); }

    /** What the client runs {@code capability} with, the player's picks included; null when its mod does not say. */
    public @Nullable Map<String, Double> running(@NotNull Capability capability) {
        ModSession s = providers.get(capability);
        return s == null ? null : s.running(capability);
    }

    /** Whether the player turned a server's rules off in any of their mods. */
    public boolean refuses() {
        for (ModSession s : sessions) if (s.refuses()) return true;
        return false;
    }

    public boolean testing() {
        for (ModSession s : sessions) if (s.testing()) return true;
        return false;
    }

    public boolean offered(@NotNull Capability capability) {
        for (ModSession s : sessions) if (s.offers().contains(capability)) return true;
        return false;
    }

    /** Whether some session could be given {@code capability}. */
    public boolean canTake(@NotNull Capability capability) {
        for (ModSession s : sessions) if (fits(s, capability)) return true;
        return false;
    }

    private static boolean fits(ModSession s, Capability c) {
        return s.offers().contains(c) && (c.kind() != Capability.Kind.WIRE || s.advertised());
    }

    /** Sessions able to take {@code c}, best first: the order's mod ids, then each mod's own priority for it. */
    private List<ModSession> ranked(Capability c, Map<Capability, List<String>> order) {
        List<String> preferred = order.getOrDefault(c, List.of());
        List<ModSession> out = new ArrayList<>();
        for (ModSession s : sessions) if (fits(s, c)) out.add(s);
        out.sort(Comparator.comparingInt((ModSession s) -> {
                    int i = preferred.indexOf(s.mod().id());
                    return i < 0 ? Integer.MAX_VALUE : i;
                }).thenComparing(Comparator.comparingInt((ModSession s) -> s.mod().priority(c)).reversed()));
        return out;
    }

    public @NotNull Map<ModSession, Set<Capability>> assign(@NotNull Set<Capability> wanted) {
        return assign(wanted, Map.of());
    }

    /**
     * One provider per wanted capability, ranked per capability ({@link #ranked}); traits go to whoever ranks first,
     * wanted or not. Returns each session's set to send, empty included, so a mod that lost a capability is told
     * to stop.
     */
    public synchronized @NotNull Map<ModSession, Set<Capability>> assign(@NotNull Set<Capability> wanted,
                                                                         @NotNull Map<Capability, List<String>> order) {
        Map<Capability, ModSession> next = new HashMap<>();
        Map<ModSession, Set<Capability>> sends = new LinkedHashMap<>();
        Set<Capability> traits = new HashSet<>();
        for (ModSession s : sessions) {
            sends.put(s, new HashSet<>());
            for (Capability c : s.offers()) if (c.kind() == Capability.Kind.TRAIT) traits.add(c);
        }
        for (Capability c : traits) next.put(c, ranked(c, order).getFirst());
        for (Capability c : wanted) {
            if (c.kind() == Capability.Kind.TRAIT) continue;
            List<ModSession> ranked = ranked(c, order);
            if (ranked.isEmpty()) continue;
            next.put(c, ranked.getFirst());
            sends.get(ranked.getFirst()).add(c);
        }
        providers = Map.copyOf(next);
        return sends;
    }

    private static String named(ModSession s, Capability c) {
        Map<String, Double> running = s.running(c);
        return running == null || running.isEmpty() ? c.id() : c.id() + new TreeMap<>(running);
    }

    @Override
    public String toString() {
        return sessions.stream().map(s -> s.mod().id() + " " + s.version() + " " + providers.entrySet().stream()
                        .filter(e -> e.getValue() == s).map(e -> named(s, e.getKey())).sorted().toList())
                .collect(Collectors.joining(", ", "[", "]"));
    }
}
