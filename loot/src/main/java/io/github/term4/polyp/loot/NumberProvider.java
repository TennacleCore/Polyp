package io.github.term4.polyp.loot;

/** A number rolled per use ({@code minecraft:constant}, {@code uniform}, {@code binomial}, or an app's own). */
@FunctionalInterface
public interface NumberProvider {

    float getFloat(LootContext ctx);

    default int getInt(LootContext ctx) {
        return Math.round(getFloat(ctx));
    }

    static NumberProvider constant(float value) {
        return ctx -> value;
    }

    // Mth.nextInt / nextFloat: a degenerate range yields min without drawing
    static NumberProvider uniform(NumberProvider min, NumberProvider max) {
        return new NumberProvider() {
            @Override public float getFloat(LootContext ctx) {
                float lo = min.getFloat(ctx), hi = max.getFloat(ctx);
                return lo >= hi ? lo : ctx.random().nextFloat() * (hi - lo) + lo;
            }

            @Override public int getInt(LootContext ctx) {
                int lo = min.getInt(ctx), hi = max.getInt(ctx);
                return lo >= hi ? lo : ctx.random().nextInt(hi - lo + 1) + lo;
            }
        };
    }

    static NumberProvider binomial(NumberProvider n, NumberProvider p) {
        return new NumberProvider() {
            @Override public int getInt(LootContext ctx) {
                int trials = n.getInt(ctx), hits = 0;
                float chance = p.getFloat(ctx);
                for (int i = 0; i < trials; i++) if (ctx.random().nextFloat() < chance) hits++;
                return hits;
            }

            @Override public float getFloat(LootContext ctx) {
                return getInt(ctx);
            }
        };
    }
}
