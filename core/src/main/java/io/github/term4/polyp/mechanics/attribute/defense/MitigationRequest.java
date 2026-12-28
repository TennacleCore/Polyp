package io.github.term4.polyp.mechanics.attribute.defense;

import net.minestom.server.item.ItemStack;
import org.jetbrains.annotations.Nullable;
import java.util.Random;
import java.util.Set;
import io.github.term4.polyp.mechanics.attribute.AttributeSystem;

/**
 * The per-hit inputs the damage side hands {@link AttributeSystem#mitigate}:
 * the {@link ProtectionCategory categories} that gate EPF, the {@link Bypass} spec, and the {@code random} driving the
 * 1.8 EPF roll, and the weapon that armor effectiveness reads.
 */
public record MitigationRequest(Set<ProtectionCategory> categories, Bypass bypass, Random random, @Nullable ItemStack weapon) {

    public static MitigationRequest of(Set<ProtectionCategory> categories, Bypass bypass, Random random) {
        return of(categories, bypass, random, null);
    }

    public static MitigationRequest of(Set<ProtectionCategory> categories, Bypass bypass, Random random, @Nullable ItemStack weapon) {
        return new MitigationRequest(categories, bypass != null ? bypass : Bypass.NONE, random, weapon);
    }
}
