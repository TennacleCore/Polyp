package io.github.term4.polyp.mechanics.blocks;

import io.github.term4.polyp.mechanics.blocks.BlocksConfig.Placement;
import io.github.term4.polyp.world.MechanicsWorld;
import net.minestom.server.instance.block.Block;
import net.minestom.server.instance.block.BlockFace;
import net.minestom.server.instance.block.rule.BlockPlacementRule;
import org.jetbrains.annotations.Nullable;

/** One block's slot: MODERN runs the rule this one replaced, LEGACY runs 1.8's. */
final class EraPlacementRule extends BlockPlacementRule {

    final @Nullable BlockPlacementRule modern;
    private final LegacyPlacement legacy;
    private final BlocksSystem system;

    EraPlacementRule(Block block, @Nullable BlockPlacementRule modern, LegacyPlacement legacy, BlocksSystem system) {
        super(block);
        this.modern = modern;
        this.legacy = legacy;
        this.system = system;
    }

    private boolean legacy(Block.Getter view) {
        return system.installed() && view instanceof Block.Setter && system.placement(MechanicsWorld.ofView(view), getBlock()) == Placement.LEGACY;
    }

    @Override
    public @Nullable Block blockPlace(PlacementState state) {
        if (!legacy(state.instance())) return LegacyPlacement.modern(state, modern);
        BlockFace side = state.blockFace() != null ? state.blockFace() : BlockFace.TOP;
        if (!legacy.allows(state.instance(), state.placePosition(), side, LegacyPlacement.yaw(state), state.block())) return null;
        return legacy.place(state, modern);
    }

    @Override
    public Block blockUpdate(UpdateState state) {
        if (!legacy(state.instance())) return modern != null ? modern.blockUpdate(state) : super.blockUpdate(state);
        Block kept = legacy.update(state, modern);
        if (kept != null) return kept;
        system.fall(MechanicsWorld.ofView(state.instance()), state.blockPosition().asBlockVec(), state.currentBlock());
        return Block.AIR;
    }

    @Override
    public boolean isSelfReplaceable(Replacement replacement) {
        return modern != null ? modern.isSelfReplaceable(replacement) : super.isSelfReplaceable(replacement);
    }

    @Override
    public int maxUpdateDistance() {
        return modern != null ? modern.maxUpdateDistance() : super.maxUpdateDistance();
    }
}
