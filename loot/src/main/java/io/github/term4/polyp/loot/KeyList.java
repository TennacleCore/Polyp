package io.github.term4.polyp.loot;

import net.kyori.adventure.key.Key;
import net.minestom.server.registry.RegistryKey;
import net.minestom.server.registry.RegistryTag;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Function;

/** A JSON {@code id}, {@code #tag} or list of either; tags resolve against their registry when read. */
public record KeyList(Set<Key> ids, List<Key> tags, Function<Key, @Nullable RegistryTag<?>> lookup) {

    public boolean contains(Key key) {
        if (ids.contains(key)) return true;
        for (Key tag : tags) {
            RegistryTag<?> t = lookup.apply(tag);
            if (t == null) continue;
            for (RegistryKey<?> k : t) if (k.key().equals(key)) return true;
        }
        return false;
    }

    /** Every id, tags expanded, in order. */
    public List<Key> keys() {
        Set<Key> out = new LinkedHashSet<>(ids);
        for (Key tag : tags) {
            RegistryTag<?> t = lookup.apply(tag);
            if (t != null) for (RegistryKey<?> k : t) out.add(k.key());
        }
        return new ArrayList<>(out);
    }
}
