package io.github.term4.polyp.mechanics.durability;

import io.github.term4.polyp.codegen.GenerateBuilder;
import io.github.term4.polyp.config.FieldValue;
import io.github.term4.polyp.config.SubjectContext;
import io.github.term4.polyp.mechanics.damage.types.DamageType;
import net.minestom.server.entity.Entity;
import net.minestom.server.entity.EquipmentSlot;
import net.minestom.server.instance.block.Block;
import net.minestom.server.item.ItemStack;
import org.jetbrains.annotations.Nullable;

/** Per-scope item durability, via the {@code durability} profile member. Unset knobs resolve modern. */
@GenerateBuilder
public final class DurabilityConfig {

    /**
     * The holder whose item wears, and what wore it.
     *
     * @param block  the block a break wore it on, else null
     * @param damage the damage an armor piece took, before armor; 0 elsewhere
     */
    public record DurabilityContext(@Nullable Entity subject, ItemStack item, @Nullable EquipmentSlot slot,
                                    @Nullable Block block, float damage, @Nullable DamageType damageType)
            implements SubjectContext {
        public DurabilityContext(@Nullable Entity subject) { this(subject, ItemStack.AIR, null, null, 0, null); }
    }

    /** Unset = active. */
    public final @Nullable FieldValue<DurabilityContext, Boolean> enabled;
    /** Whether the holder's items wear at all; unset, a creative player's never do. */
    public final @Nullable FieldValue<DurabilityContext, Boolean> wears;
    /** The chance each point of wear is shrugged off; unset, Unbreaking's. */
    public final @Nullable FieldValue<DurabilityContext, Double> ignoreChance;
    /** 1.8 breaks an item one use past its max damage; modern at it. */
    public final @Nullable FieldValue<DurabilityContext, Boolean> breaksPastMax;
    /** Wear on the weapon for a hit that lands; unset, its {@code weapon} component's. */
    public final @Nullable FieldValue<DurabilityContext, Integer> attackWear;
    /** Wear on the main hand for a broken block; unset, {@code Item.mineBlock} with its {@code tool} component. */
    public final @Nullable FieldValue<DurabilityContext, Integer> blockWear;
    /** Wear on each armor piece for a hit armor applies to; unset, a player's {@code max(1, damage / 4)}. */
    public final @Nullable FieldValue<DurabilityContext, Integer> armorWear;
    /** Extra wear on a helmet something fell on; unset, {@link #armorWear}'s default. */
    public final @Nullable FieldValue<DurabilityContext, Integer> helmetWear;

    private DurabilityConfig(Builder b) {
        this.enabled = b.enabled;
        this.wears = b.wears;
        this.ignoreChance = b.ignoreChance;
        this.breaksPastMax = b.breaksPastMax;
        this.attackWear = b.attackWear;
        this.blockWear = b.blockWear;
        this.armorWear = b.armorWear;
        this.helmetWear = b.helmetWear;
    }

    public DurabilityConfig fromBase(DurabilityConfig base) {
        Builder b = new Builder();
        b.mergeKnobs(this, base);
        return b.build();
    }

    public Builder toBuilder() { return new Builder(this); }
    public static Builder builder() { return new Builder(); }
    public static Builder builder(@Nullable DurabilityConfig base) { return base != null ? new Builder(base) : new Builder(); }

    public static final class Builder extends DurabilityConfigBuilderBase<Builder> {
        @Override protected Builder self() { return this; }
        Builder() {}
        Builder(DurabilityConfig c) { super(c); }
        public DurabilityConfig build() { return new DurabilityConfig(this); }
    }
}
