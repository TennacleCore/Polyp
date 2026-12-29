package io.github.term4.polyp.mechanics.projectile.types;

import io.github.term4.polyp.fx.Fx;
import net.kyori.adventure.key.Key;
import net.minestom.server.entity.EntityType;
import net.minestom.server.item.Material;
import org.jetbrains.annotations.Nullable;

/** 26.4's ice ball: a snowball that deals {@code ceil(speed × 1.3)} in the vanilla preset. */
public final class IceBall extends ThrowableItemType {

    public static final Key KEY = Key.key("minecraft:ice_ball");
    public static final IceBall INSTANCE = new IceBall();

    private IceBall() {
        super(KEY, "Ice Ball", EntityType.ICE_BALL, Material.ICE_BALL);
    }

    @Override protected Key throwSound() { return Fx.THROW_ICE_BALL; }

    @Override public @Nullable Key hitSound() { return Fx.ICE_BALL_BREAK; }
}
