package io.github.term4.polyp.mechanics.attribute.catalog.enchant;

import io.github.term4.polyp.item.Enchants;
import net.kyori.adventure.key.Key;
import net.minestom.server.entity.Entity;
import net.minestom.server.entity.Player;
import org.jetbrains.annotations.Nullable;

/** Looting: what the mob's drops read; only a player killer's main hand counts, both eras. */
public final class Looting {

    public static final Key KEY = Key.key("minecraft:looting");

    private Looting() {}

    public static int level(@Nullable Entity killer) {
        return killer instanceof Player p ? Math.max(0, Enchants.level(p.getItemInMainHand(), KEY)) : 0;
    }
}
