package io.github.term4.polyp.mechanics.consumable;

import io.github.term4.polyp.mechanics.consumable.ConsumableConfigResolver.ConsumableContext;
import net.minestom.server.component.DataComponents;
import net.minestom.server.item.component.ConsumeEffect;
import org.jetbrains.annotations.Nullable;

import java.util.HashMap;
import java.util.Map;

/** Runs an item's {@code consume_effects}: each effect kind maps to a handler, an unmapped kind is skipped. */
public final class ConsumeEffects {

    @FunctionalInterface
    public interface Handler<E extends ConsumeEffect> {
        void apply(ConsumableContext ctx, E effect);
    }

    private final Map<Class<?>, Handler<?>> handlers;

    private ConsumeEffects(Builder b) {
        this.handlers = Map.copyOf(b.handlers);
    }

    public void run(ConsumableContext ctx) {
        var consumable = ctx.item().get(DataComponents.CONSUMABLE);
        if (consumable == null) return;
        for (ConsumeEffect effect : consumable.effects()) apply(ctx, effect);
    }

    @SuppressWarnings("unchecked")
    private <E extends ConsumeEffect> void apply(ConsumableContext ctx, E effect) {
        Handler<E> handler = (Handler<E>) handlers.get(effect.getClass());
        if (handler != null) handler.apply(ctx, effect);
    }

    public @Nullable Handler<?> handler(Class<? extends ConsumeEffect> kind) { return handlers.get(kind); }

    public Builder toBuilder() { return new Builder(this); }
    public static Builder builder() { return new Builder(); }

    public static final class Builder {
        private final Map<Class<?>, Handler<?>> handlers = new HashMap<>();

        Builder() {}
        Builder(ConsumeEffects c) { handlers.putAll(c.handlers); }

        /** {@code null} removes the kind. */
        public <E extends ConsumeEffect> Builder on(Class<E> kind, @Nullable Handler<E> handler) {
            if (handler == null) handlers.remove(kind);
            else handlers.put(kind, handler);
            return this;
        }

        public ConsumeEffects build() { return new ConsumeEffects(this); }
    }
}
