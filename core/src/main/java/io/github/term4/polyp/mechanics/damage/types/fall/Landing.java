package io.github.term4.polyp.mechanics.damage.types.fall;

import io.github.term4.polyp.mechanics.damage.types.DamageType;
import net.minestom.server.instance.block.Block;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/**
 * What the block landed on makes of a fall: {@code distance * factor + extra}, then {@code damageModifier} on the
 * damage (null = the config's), dealt as {@code type}.
 */
public record Landing(double factor, double extra, @Nullable Float damageModifier, @NotNull DamageType type) {

    @FunctionalInterface
    public interface Rule {
        @NotNull Landing on(@NotNull Block block);
    }

    public static final Landing PLAIN = new Landing(1, 0, null, FallDamage.INSTANCE);

    private static final Landing CUSHIONED = new Landing(1, 0, 0.2f, FallDamage.INSTANCE);
    private static final Landing BED = new Landing(0.5, 0, null, FallDamage.INSTANCE);
    private static final Landing STALAGMITE = new Landing(1, 2.5, 2f, StalagmiteDamage.INSTANCE);

    /** 26's {@code fallOn} overrides. */
    public static final Rule MODERN = Landing::modern;

    private static Landing modern(Block on) {
        if (on.compare(Block.HAY_BLOCK) || on.compare(Block.HONEY_BLOCK)) return CUSHIONED;
        if (on.compare(Block.POINTED_DRIPSTONE)) {
            return "up".equals(on.getProperty("vertical_direction")) && "tip".equals(on.getProperty("thickness")) ? STALAGMITE : PLAIN;
        }
        return on.key().value().endsWith("_bed") ? BED : PLAIN;
    }
}
