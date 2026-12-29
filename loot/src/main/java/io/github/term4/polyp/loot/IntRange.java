package io.github.term4.polyp.loot;

import org.jetbrains.annotations.Nullable;

/** Vanilla's {@code IntRange}: either bound may be absent. */
public record IntRange(@Nullable NumberProvider min, @Nullable NumberProvider max) {

    public int clamp(LootContext ctx, int value) {
        if (min != null) value = Math.max(min.getInt(ctx), value);
        if (max != null) value = Math.min(max.getInt(ctx), value);
        return value;
    }

    public boolean test(LootContext ctx, int value) {
        return (min == null || value >= min.getInt(ctx)) && (max == null || value <= max.getInt(ctx));
    }
}
