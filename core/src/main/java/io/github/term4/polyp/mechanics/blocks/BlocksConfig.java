package io.github.term4.polyp.mechanics.blocks;

import io.github.term4.polyp.codegen.GenerateBuilder;
import io.github.term4.polyp.config.Config;
import io.github.term4.polyp.config.FieldValue;
import io.github.term4.polyp.mechanics.blocks.BlocksConfigResolver.BlocksContext;
import io.github.term4.polyp.vri.BlockDrops.DropRule;
import org.jetbrains.annotations.Nullable;

import java.util.function.Function;

/** Block placement and digging per scope; unset knobs resolve modern. */
@GenerateBuilder
public final class BlocksConfig extends Config<BlocksContext, BlocksConfig> {

    public enum Placement {
        /** The rule the app registered for the block. */
        MODERN,
        LEGACY
    }

    /** 1.8: adjacency pairs, the new chest turns the old one, and beside two (or a pair) nothing lands. */
    public final @Nullable FieldValue<BlocksContext, Placement> chestPlacement;
    /** 1.8: a rail turns to its neighbors, never to the placer's look, and one alone runs north to south. */
    public final @Nullable FieldValue<BlocksContext, Placement> railPlacement;
    /** Pistons, dispensers and droppers. 1.8: up or down by where the placer stands, not by the pitch. */
    public final @Nullable FieldValue<BlocksContext, Placement> facingPlacement;
    /** Torches, ladders, buttons, levers, tripwire hooks, signs, heads and vines. 1.8: not on glass, ice or glowstone. */
    public final @Nullable FieldValue<BlocksContext, Placement> attachPlacement;
    /** Beds, trapdoors, fence gates and pumpkins. 1.8: not in the air, a trapdoor only on a block's side. */
    public final @Nullable FieldValue<BlocksContext, Placement> groundPlacement;
    /** What a {@code LEGACY} rail, torch or the like drops once nothing holds it; null, it is simply gone. */
    public final @Nullable FieldValue<BlocksContext, DropRule> falls;
    /**
     * How much of a dig the server must have counted for a finish to break the block ({@code PlayerInteractManager}:
     * 0.7 in both eras); unset, any finish breaks it.
     */
    public final @Nullable FieldValue<BlocksContext, Double> digFinishShare;
    /** A finish short of the share still breaks the block once the server's own count reaches a whole dig (vanilla). */
    public final @Nullable FieldValue<BlocksContext, Boolean> digFinishLate;

    private BlocksConfig(Builder b) {
        super(b.subConfig);
        this.chestPlacement = b.chestPlacement;
        this.railPlacement = b.railPlacement;
        this.facingPlacement = b.facingPlacement;
        this.attachPlacement = b.attachPlacement;
        this.groundPlacement = b.groundPlacement;
        this.falls = b.falls;
        this.digFinishShare = b.digFinishShare;
        this.digFinishLate = b.digFinishLate;
    }

    @Override
    public BlocksConfig fromBase(BlocksConfig base) {
        Builder b = new Builder();
        b.subConfig(subConfig != null ? subConfig : base.subConfig);
        b.mergeKnobs(this, base);
        return b.build();
    }

    public static Builder builder() { return new Builder(); }
    public Builder toBuilder() { return new Builder(this); }

    public static final class Builder extends BlocksConfigBuilderBase<Builder> {

        @Override protected Builder self() { return this; }

        private Function<BlocksContext, BlocksConfig> subConfig;

        Builder() {}
        Builder(BlocksConfig c) {
            super(c);
            subConfig = c.subConfig;
        }

        public Builder subConfig(Function<BlocksContext, BlocksConfig> fn) { subConfig = fn; return this; }

        public BlocksConfig build() { return new BlocksConfig(this); }
    }
}
