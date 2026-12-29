package io.github.term4.polyp.loot;

import java.util.function.Consumer;

/** A pool entry. Composite entries hand out their children's choices; singletons hand out themselves. */
@FunctionalInterface
public interface LootEntry {

    /** False when this entry's conditions fail, which {@code alternatives} and {@code sequence} read. */
    boolean expand(LootContext ctx, Consumer<Choice> out);

    interface Choice {
        int weight(float luck);

        void create(Consumer<Drop> out, LootContext ctx);
    }
}
