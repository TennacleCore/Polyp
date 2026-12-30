package io.github.term4.polyp.vri.explosives;

import io.github.term4.polyp.mechanics.explosion.Blast;
import io.github.term4.polyp.world.MechanicsWorld;
import net.minestom.server.item.ItemStack;
import net.minestom.server.item.Material;
import net.minestom.server.world.attribute.EnvironmentAttribute;
import net.minestom.server.world.attribute.EnvironmentAttributeMap;

import java.util.function.Predicate;

/**
 * @param maxCharge at most 4, the block's own limit
 * @param works     where a charged anchor holds; elsewhere using it blows it up
 */
public record RespawnAnchorRules(Predicate<ItemStack> charger, int maxCharge, Predicate<MechanicsWorld> works,
                                 float power, Blast blast) {

    /** The dimension type's {@code respawn_anchor_works}. */
    public static final Predicate<MechanicsWorld> DIMENSION = world -> {
        EnvironmentAttributeMap.Entry<?, ?> entry = world.instance().getCachedDimensionType().attributes()
                .entries().get(EnvironmentAttribute.RESPAWN_ANCHOR_WORKS);
        return entry != null && Boolean.TRUE.equals(entry.argument());
    };

    public static final RespawnAnchorRules VANILLA = new RespawnAnchorRules(
            item -> item.material() == Material.GLOWSTONE, 4, DIMENSION, 5.0F, Blast.BURNING);
}
