package io.github.term4.polyp.mechanics.blocks;

import io.github.term4.polyp.Services;
import io.github.term4.polyp.codegen.CheckResolveOrder;
import io.github.term4.polyp.config.FieldValue;
import io.github.term4.polyp.config.SubjectContext;
import io.github.term4.polyp.mechanics.blocks.BlocksConfig.Placement;
import io.github.term4.polyp.vri.BlockDrops.DropRule;
import io.github.term4.polyp.world.MechanicsWorld;
import net.minestom.server.entity.Entity;
import org.jetbrains.annotations.Nullable;

@CheckResolveOrder
public final class BlocksConfigResolver {

    private BlocksConfigResolver() {}

    /** One world's placements. No subject: a pair is world state, so every placer in a world pairs the same way. */
    public record BlocksContext(@Nullable MechanicsWorld world, Services services) implements SubjectContext {
        @Override public @Nullable Entity subject() { return null; }
    }

    public record ResolvedBlocksConfig(Placement chestPlacement, Placement railPlacement, Placement facingPlacement,
                                       Placement attachPlacement, Placement groundPlacement, @Nullable DropRule falls,
                                       @Nullable Double digFinishShare, boolean digFinishLate) {}

    /** Plain values; {@code null} config = modern. */
    public static ResolvedBlocksConfig resolve(@Nullable BlocksConfig config, BlocksContext ctx) {
        BlocksConfig cfg = config != null ? config.withOverlay(ctx) : null;
        return new ResolvedBlocksConfig(
                FieldValue.resolve(cfg != null ? cfg.chestPlacement : null, ctx, Placement.MODERN),
                FieldValue.resolve(cfg != null ? cfg.railPlacement : null, ctx, Placement.MODERN),
                FieldValue.resolve(cfg != null ? cfg.facingPlacement : null, ctx, Placement.MODERN),
                FieldValue.resolve(cfg != null ? cfg.attachPlacement : null, ctx, Placement.MODERN),
                FieldValue.resolve(cfg != null ? cfg.groundPlacement : null, ctx, Placement.MODERN),
                FieldValue.resolve(cfg != null ? cfg.falls : null, ctx),
                FieldValue.resolve(cfg != null ? cfg.digFinishShare : null, ctx),
                FieldValue.resolve(cfg != null ? cfg.digFinishLate : null, ctx, true));
    }
}
