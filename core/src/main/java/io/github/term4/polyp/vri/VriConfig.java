package io.github.term4.polyp.vri;

import io.github.term4.polyp.codegen.GenerateBuilder;
import io.github.term4.polyp.config.FieldValue;
import io.github.term4.polyp.config.SubjectContext;
import io.github.term4.polyp.entity.DroppedItemEntity;
import io.github.term4.polyp.entity.EndCrystalEntity;
import io.github.term4.polyp.entity.TntMinecart;
import io.github.term4.polyp.vri.explosives.RespawnAnchorRules;
import net.minestom.server.entity.Entity;
import org.jetbrains.annotations.Nullable;

/** Toggles for the VRI (Vanilla Re-Implemented) behaviors, per scope via {@code MechanicsKeys.VRI}; the set grows as chests / deaths etc. land. */
@GenerateBuilder
public final class VriConfig {

    /** What a VRI knob resolves against: the player breaking, dropping, picking up or igniting. */
    public record VriContext(@Nullable Entity subject) implements SubjectContext {}

    /** Default off. */
    public final @Nullable FieldValue<VriContext, Boolean> blockBreakProgress;
    /** Unset = off; compose custom loot with {@link BlockDrops#chain}. */
    public final @Nullable FieldValue<VriContext, BlockDrops.DropRule> blockDrops;
    /** Unset resolves {@code MechanicsKeys.ITEM_PHYSICS} from the profile (LEGACY fallback). */
    public final @Nullable FieldValue<VriContext, DroppedItemEntity.Model> itemPhysics;
    /** Default off. */
    public final @Nullable FieldValue<VriContext, Boolean> itemPickup;
    /** Q / drag-out. Default off. */
    public final @Nullable FieldValue<VriContext, Boolean> itemDrop;
    /** Fire parity on breaks: direct-break fizz + orphaned-fire removal. Default off. */
    public final @Nullable FieldValue<VriContext, Boolean> fireBreaks;
    /** Lit by hand (flint and steel, fire charge) or by a burning projectile ({@code lightsTnt}); redstone, fire spread and dispensers are not. Default off. */
    public final @Nullable FieldValue<VriContext, Boolean> tntIgnite;
    /** Placing end crystals. Default off. */
    public final @Nullable FieldValue<VriContext, Boolean> endCrystals;
    /** Charging respawn anchors, and their blast outside the Nether; setting a spawn is not. Default off. */
    public final @Nullable FieldValue<VriContext, Boolean> respawnAnchors;
    /** Placing TNT minecarts on rails. Default off. */
    public final @Nullable FieldValue<VriContext, Boolean> tntMinecarts;
    /** Read from the placer, or a cart no one placed. Unset = {@link TntMinecart#MODERN}. */
    public final @Nullable FieldValue<VriContext, TntMinecart.Rules> tntMinecartRules;
    /** Read from the placer. Unset = {@link EndCrystalEntity#VANILLA}. */
    public final @Nullable FieldValue<VriContext, EndCrystalEntity.Rules> endCrystalRules;
    /** Unset = {@link RespawnAnchorRules#VANILLA}. */
    public final @Nullable FieldValue<VriContext, RespawnAnchorRules> respawnAnchorRules;
    /** Unset {@link TossRules#VANILLA}, both eras. */
    public final @Nullable FieldValue<VriContext, TossRules> tossRules;

    private VriConfig(Builder b) {
        blockBreakProgress = b.blockBreakProgress;
        blockDrops = b.blockDrops;
        itemPhysics = b.itemPhysics;
        itemPickup = b.itemPickup;
        itemDrop = b.itemDrop;
        fireBreaks = b.fireBreaks;
        tntIgnite = b.tntIgnite;
        endCrystals = b.endCrystals;
        respawnAnchors = b.respawnAnchors;
        tntMinecarts = b.tntMinecarts;
        tntMinecartRules = b.tntMinecartRules;
        endCrystalRules = b.endCrystalRules;
        respawnAnchorRules = b.respawnAnchorRules;
        tossRules = b.tossRules;
    }

    /** A boolean toggle for {@code actor}; unset is off. */
    public static boolean on(@Nullable FieldValue<VriContext, Boolean> knob, @Nullable Entity actor) {
        return Boolean.TRUE.equals(FieldValue.resolve(knob, new VriContext(actor)));
    }

    public static Builder builder() { return new Builder(); }

    /** {@link #all()} with {@code drops} in place of {@link BlockDrops#SELF}. */
    public static VriConfig all(BlockDrops.DropRule drops) {
        return all().toBuilder().blockDrops(drops).build();
    }

    /** Everything on: {@link BlockDrops#SELF} drops, item physics from the profile. */
    public static VriConfig all() {
        return builder().blockBreakProgress(true)
                .blockDrops(BlockDrops.SELF).itemPickup(true).itemDrop(true).fireBreaks(true).tntIgnite(true)
                .endCrystals(true).respawnAnchors(true).tntMinecarts(true).build();
    }

    public Builder toBuilder() { return new Builder(this); }

    /** Merges this config over {@code base}. */
    public VriConfig fromBase(VriConfig base) {
        Builder b = new Builder();
        b.mergeKnobs(this, base);
        return b.build();
    }

    public static final class Builder extends VriConfigBuilderBase<Builder> {

        @Override protected Builder self() { return this; }

        Builder() {}
        Builder(VriConfig c) { super(c); }

        public VriConfig build() { return new VriConfig(this); }
    }
}
